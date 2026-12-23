import { BadRequestException, Injectable, NotFoundException, OnModuleInit } from '@nestjs/common';
import { CapturedMessage, MoneyAccount, Prisma } from '@prisma/client';
import { createHash, randomBytes } from 'node:crypto';
import { tokenPrefix } from '../../access-tokens/scopes';
import { AuditService } from '../../audit/audit.service';
import { InboxService } from '../../inbox/inbox.service';
import { AuthService } from '../../auth/auth.service';
import { ProofDto } from '../../auth/dto/account.dto';
import { ChangesService } from '../../changes/changes.service';
import { linkTokenHash } from '../../crypto/link-token';
import { SecretBox } from '../../crypto/secret-box.service';
import { fractionDigits } from '../../exchange-rates/exchange-rates.service';
import { MaintenanceScheduler } from '../../jobs/maintenance.scheduler';
import { PrismaService } from '../../prisma/prisma.service';
import { localDate } from '../../recurrence/dates';
import { CaptureMessageDto, IgnoreCaptureDto, RecordCaptureDto } from '../dto/capture.dto';
import { CategoriesService, merchantFor, renameOf } from '../categories.service';
import { guessCategory } from '../merchant-categories';
import { CreateExpenseDto } from '../dto/spending.dto';
import { SpendingService } from '../spending.service';
import { chatAllowed, DigitalPaymentApp, MessageDirection, normalise, paymentLabelOf } from './bank-messages';
import { accountFor, autoRecordable, ignoredSender, leavesAccount, matchWindowMs, Movement, pairFor, paysCard, payoffMatch, payoffWindowMs, sameMovement, transferCounterpart } from './matching';
import { CorrectedFields, fixturesOf, ParsedFields, reportOf } from './parser-reports';
import { SenderRulesService } from './sender-rules.service';
import { MovementKind } from './senders/template';
import { openSuggestion, sealSuggestion } from './sealed-suggestion';
import { bankRegions } from './senders';
import { parserVersion, parseMessage } from './sms-parser';

const dayMs = 24 * 60 * 60 * 1000;
const keepTextForMs = 90 * dayMs;
const deviceTokenMs = 90 * dayMs;
const deviceTokenName = 'Android phone';

export interface Suggestion {
  direction: MessageDirection | null;
  amountMinor: number | null;
  currency: string | null;
  merchant: string | null;
  cardDigits: string | null;
  accountId: string | null;
  availableMinor: number | null;
  paymentLabel?: DigitalPaymentApp | null;
  movement?: MovementKind | null;
  occurredOn?: string | null;
  reference?: string | null;
  confidence?: number;
  templateId?: string | null;
  title?: string;
  category?: string | null;
  transfer?: { expenseId: string; fromAccountId: string; toAccountId: string } | null;
}

const movementFields = {
  id: true,
  accountId: true,
  amountMinor: true,
  currency: true,
  direction: true,
  reference: true,
  occurredAt: true,
  merchant: true,
  paymentLabel: true,
  cardDigits: true,
  captures: { select: { sender: true, textSealed: true } },
} satisfies Prisma.ExpenseSelect;

type MovementRow = Prisma.ExpenseGetPayload<{ select: typeof movementFields }>;

const toMinor = (amount: number, currency: string) => Math.round(amount * 10 ** fractionDigits(currency));
const toMajor = (minor: number | null, currency: string | null) => (minor === null || !currency ? null : minor / 10 ** fractionDigits(currency));

@Injectable()
export class CaptureService implements OnModuleInit {
  constructor(
    private readonly prisma: PrismaService,
    private readonly box: SecretBox,
    private readonly spending: SpendingService,
    private readonly categories: CategoriesService,
    private readonly senderRules: SenderRulesService,
    private readonly maintenance: MaintenanceScheduler,
    private readonly changes: ChangesService,
    private readonly auth: AuthService,
    private readonly audit: AuditService,
    private readonly inbox: InboxService,
  ) {}

  onModuleInit() {
    this.maintenance.register(async (now) => {
      const before = new Date(now.getTime() - keepTextForMs);
      await this.prisma.capturedMessage.updateMany({ where: { createdAt: { lt: before }, expenseId: { not: null }, textSealed: { not: null } }, data: { textSealed: null } });
      await this.prisma.capturedMessage.deleteMany({ where: { createdAt: { lt: before }, expenseId: null } });
      const legacy = await this.prisma.capturedMessage.findMany({ where: { suggestion: { path: ['sealed'], equals: Prisma.AnyNull } }, select: { id: true, suggestion: true }, take: 500 });
      for (const row of legacy) {
        await this.prisma.capturedMessage.update({ where: { id: row.id }, data: { suggestion: sealSuggestion(this.box, row.suggestion) } });
      }
    });
  }

  async connectDevice(userId: string, proof: ProofDto) {
    await this.auth.reauthenticate(userId, proof);
    const replaced = await this.prisma.accessToken.updateMany({
      where: { userId, revokedAt: null, OR: [{ scopes: { equals: ['spending:capture'] } }, { name: { startsWith: deviceTokenName } }] },
      data: { revokedAt: new Date() },
    });
    const token = `${tokenPrefix}${randomBytes(32).toString('base64url')}`;
    const expiresAt = new Date(Date.now() + deviceTokenMs);
    await this.prisma.accessToken.create({
      data: { userId, name: deviceTokenName, tokenHash: linkTokenHash(token), scopes: ['spending:capture'], expiresAt },
    });
    if (replaced.count > 0) await this.audit.record(userId, 'capture_device_revoked', { name: deviceTokenName });
    await this.audit.record(userId, 'capture_device_connected', { name: deviceTokenName });
    return { token, expiresAt };
  }

  async bankRegions(userId: string) {
    const { mutedBankRegions } = await this.prisma.user.findUniqueOrThrow({ where: { id: userId }, select: { mutedBankRegions: true } });
    const available = Object.keys(bankRegions);
    return { regions: available.filter((region) => !mutedBankRegions.includes(region)), available };
  }

  async chooseBankRegions(userId: string, regions: string[]) {
    await this.prisma.user.update({ where: { id: userId }, data: { mutedBankRegions: Object.keys(bankRegions).filter((region) => !regions.includes(region)) } });
    return this.bankRegions(userId);
  }

  async receive(userId: string, input: CaptureMessageDto) {
    const sender = input.from.trim();
    if (!chatAllowed(sender, input.allowedChats, input.app, input.text, input.chat)) {
      return { status: 'ignored', reason: 'chat' };
    }
    const user = await this.prisma.user.findUniqueOrThrow({ where: { id: userId }, select: { timeZone: true, mutedBankRegions: true } });
    const read = parseMessage(sender, input.text, input.app, Object.keys(bankRegions).filter((region) => !user.mutedBankRegions.includes(region)));
    if (read.kind === 'ignored') return { status: 'ignored', reason: read.reason };
    const paymentLabel = paymentLabelOf(sender, input.text, input.app);
    const hash = createHash('sha256').update(`${sender.toLowerCase()}\n${normalise(input.text)}`).digest('hex');
    const seen = await this.prisma.capturedMessage.findUnique({ where: { userId_hash: { userId, hash } }, select: { status: true, expenseId: true } });
    if (seen) return { status: seen.status, expenseId: seen.expenseId };

    const [accounts, merchants, rules, categories] = await Promise.all([
      this.prisma.moneyAccount.findMany({ where: { userId }, include: { cards: { select: { last4: true } } } }),
      this.prisma.merchant.findMany({ where: { userId } }),
      this.senderRules.rulesOf(userId),
      this.categories.categories(userId),
    ]);
    if (ignoredSender(rules, sender, read.cardDigits)) return { status: 'ignored', reason: 'rule' };
    const known = read.merchant ? merchantFor(merchants, read.merchant) : null;
    if (known?.ignore) return { status: 'ignored', reason: 'rule' };
    const account = accountFor(accounts, rules, sender, read.cardDigits, paymentLabel, input.chat ?? null);
    const currency = read.currency ?? account?.currency ?? null;
    const stamp = input.sentStamp ?? input.receivedStamp;
    const receivedAt = stamp ? new Date(Number(stamp)) : new Date();
    const suggestion: Suggestion = {
      direction: read.direction,
      amountMinor: read.amount !== null && currency ? toMinor(read.amount, currency) : null,
      currency,
      merchant: read.merchant,
      cardDigits: read.cardDigits,
      accountId: account?.id ?? null,
      availableMinor: read.available !== null && account ? toMinor(read.available, account.currency) : null,
      ...(paymentLabel ? { paymentLabel } : {}),
      movement: read.movement,
      occurredOn: read.occurredOn,
      reference: read.reference,
      confidence: read.confidence,
      templateId: read.templateId,
      title: (known && renameOf(known)) ?? read.merchant ?? paymentLabel ?? sender,
      category:
        read.direction === 'received'
          ? 'other'
          : (known?.category ??
            (read.merchant ? ((await this.knownCategory(userId, read.merchant)) ?? guessCategory(read.merchant, categories)) : paymentLabel === 'InstaPay' ? 'other' : null)),
    };
    const ready = autoRecordable(suggestion);
    const own: Movement = {
      senders: [sender],
      reference: read.reference,
      accountId: suggestion.accountId,
      amountMinor: suggestion.amountMinor ?? 0,
      currency: currency ?? '',
      direction: read.direction ?? '',
      occurredAt: receivedAt,
      text: normalise(input.text),
    };
    const duplicate = ready && !!(await this.duplicateRow(userId, own));
    const pair = ready && !duplicate ? pairFor(own, await this.nearby(userId, own), new Map(accounts.map((listed) => [listed.id, listed.handle])), rules) : null;
    if (pair && !pair.confirmed) suggestion.transfer = { expenseId: pair.expenseId, fromAccountId: pair.fromAccountId, toAccountId: pair.toAccountId };
    const message = await this.prisma.capturedMessage
      .create({ data: { userId, sender, textSealed: this.box.seal(input.text), hash, receivedAt, suggestion: sealSuggestion(this.box, suggestion), parserVersion, templateId: read.templateId, confidence: read.confidence } })
      .catch((error: unknown) => {
        if (error instanceof Prisma.PrismaClientKnownRequestError && error.code === 'P2002') return null;
        throw error;
      });
    if (!message) return { status: 'review', expenseId: null };
    this.changes.notify('spending', { userId });

    const spentOn = read.occurredOn ?? localDate(user.timeZone, receivedAt);
    const paid = ready && !duplicate ? await this.payCard(userId, message, suggestion, accounts, spentOn) : undefined;
    if (paid) return { status: 'recorded', expenseId: paid };
    if (!ready || (!duplicate && (paid === null || (pair ? !pair.confirmed : !suggestion.category)))) {
      await this.inbox.notify(this.prisma, [{ userId, kind: 'capture_review', title: `Check ${suggestion.title ?? 'a captured payment'}`, body: 'Strata could not record it on its own. Review it in Spending.', link: '/spending' }]);
      return { status: 'review', expenseId: null };
    }
    const draft: CreateExpenseDto = {
      title: suggestion.title!,
      amountMinor: suggestion.amountMinor!,
      currency: currency!,
      spentOn,
      category: suggestion.category ?? 'other',
      direction: read.direction!,
      accountId: suggestion.accountId,
      merchant: read.merchant,
      cardDigits: read.cardDigits,
      ...(paymentLabel ? { paymentLabel } : {}),
    };
    const expenseId = await this.record(
      userId,
      message,
      pair ? { ...draft, title: 'Transfer', direction: 'transfer', accountId: pair.fromAccountId, toAccountId: pair.toAccountId } : draft,
    );
    return { status: 'recorded', expenseId };
  }

  async pending(userId: string) {
    const rows = await this.prisma.capturedMessage.findMany({ where: { userId, status: 'review', textSealed: { not: null } }, orderBy: { receivedAt: 'desc' }, take: 100 });
    return rows.map((row) => ({ id: row.id, sender: row.sender, text: this.box.open(row.textSealed!), receivedAt: row.receivedAt, suggestion: openSuggestion(this.box, row.suggestion) }));
  }

  async recordReviewed(userId: string, id: string, { remember, report, ...input }: RecordCaptureDto) {
    const message = await this.waiting(userId, id);
    const expenseId = await this.record(userId, message, input);
    if (remember) await this.learn(userId, message, input);
    if (report) await this.report(userId, message, input, expenseId);
    return this.spending.get(userId, expenseId);
  }

  async ignore(userId: string, id: string, input: IgnoreCaptureDto) {
    const message = await this.waiting(userId, id);
    const { merchant, cardDigits } = openSuggestion(this.box, message.suggestion);
    if (input.always === 'merchant' && !merchant) throw new BadRequestException('This message names no merchant to ignore');
    if (input.always === 'card' && !cardDigits) throw new BadRequestException('This message names no card to ignore');
    if (input.always === 'sender') await this.senderRules.ignore(userId, message.sender);
    if (input.always === 'card') await this.senderRules.ignore(userId, message.sender, cardDigits);
    if (input.always === 'merchant') await this.categories.saveRule(userId, { match: merchant!.toLowerCase(), ignore: true });
    await this.prisma.capturedMessage.update({ where: { id: message.id }, data: { status: 'ignored' } });
    this.changes.notify('spending', { userId });
  }

  async reports() {
    const rows = await this.prisma.parserReport.findMany({ orderBy: { createdAt: 'asc' } });
    return fixturesOf(rows.map((row) => ({ sender: row.sender, institution: row.institution, text: row.text, parsed: row.parsed as unknown as ParsedFields, corrected: row.corrected as unknown as CorrectedFields })));
  }

  private async waiting(userId: string, id: string) {
    const message = await this.prisma.capturedMessage.findFirst({ where: { id, userId } });
    if (!message) throw new NotFoundException('Message not found');
    if (message.status !== 'review') throw new BadRequestException('This message has already been handled');
    return message;
  }

  private async record(userId: string, message: CapturedMessage, input: CreateExpenseDto) {
    const { accountId, availableMinor, paymentLabel, movement, direction, reference } = openSuggestion(this.box, message.suggestion);
    const enriched: CreateExpenseDto = {
      ...input,
      ...(input.paymentLabel === undefined && paymentLabel ? { paymentLabel } : {}),
      ...(input.kind === undefined && movement && (input.direction === direction || (input.direction === 'transfer' && movement === 'card_payment')) ? { kind: movement } : {}),
    };
    const own: Movement = {
      senders: [message.sender],
      reference: reference ?? null,
      accountId: enriched.accountId ?? null,
      amountMinor: enriched.amountMinor,
      currency: enriched.currency,
      direction: enriched.direction ?? 'spent',
      occurredAt: message.receivedAt,
      text: '',
    };
    const expenseId =
      (await this.joinDuplicate(userId, own, enriched)) ??
      (await this.joinTransfer(userId, direction, own, enriched)) ??
      (await this.spending.capture(userId, enriched, 'sms'));
    const merchants = enriched.merchant ? await this.prisma.merchant.findMany({ where: { userId } }) : [];
    await this.prisma.$transaction([
      this.prisma.capturedMessage.update({ where: { id: message.id }, data: { status: 'recorded', expenseId } }),
      this.prisma.expense.updateMany({
        where: { id: expenseId, captureId: null },
        data: { captureId: message.id, occurredAt: message.receivedAt, reference: reference ?? null, merchantId: merchantFor(merchants, enriched.merchant ?? '')?.id ?? null },
      }),
    ]);
    if (availableMinor !== null && accountId && enriched.accountId === accountId) await this.reportBalance(accountId, availableMinor, message.receivedAt);
    this.changes.notify('spending', { userId });
    return expenseId;
  }

  private movementOf(row: MovementRow): Movement {
    return {
      id: row.id,
      senders: row.captures.map((capture) => capture.sender),
      reference: row.reference,
      accountId: row.accountId,
      amountMinor: row.amountMinor,
      currency: row.currency,
      direction: row.direction,
      occurredAt: row.occurredAt,
      text: normalise([row.merchant ?? '', ...row.captures.map((capture) => (capture.textSealed ? this.box.open(capture.textSealed) : ''))].join(' ')),
    };
  }

  private window(own: Movement) {
    const at = own.occurredAt!.getTime();
    return { gte: new Date(at - matchWindowMs), lte: new Date(at + matchWindowMs) };
  }

  private async duplicateRow(userId: string, own: Movement) {
    if (!own.direction || own.direction === 'transfer' || !own.currency) return null;
    const rows = await this.prisma.expense.findMany({
      where: {
        userId,
        trashedAt: null,
        source: 'sms',
        direction: own.direction,
        OR: [...(own.reference ? [{ reference: own.reference }] : []), { amountMinor: own.amountMinor, currency: own.currency, occurredAt: this.window(own) }],
      },
      orderBy: { occurredAt: 'desc' },
      select: movementFields,
    });
    return rows.find((row) => sameMovement(own, this.movementOf(row))) ?? null;
  }

  private async joinDuplicate(userId: string, own: Movement, input: CreateExpenseDto) {
    const duplicate = await this.duplicateRow(userId, own);
    if (!duplicate) return null;
    const updates: Partial<CreateExpenseDto> = {};
    if (input.paymentLabel && !duplicate.paymentLabel) updates.paymentLabel = input.paymentLabel;
    if (input.cardDigits && !duplicate.cardDigits) updates.cardDigits = input.cardDigits;
    if (Object.keys(updates).length > 0) await this.spending.update(userId, duplicate.id, updates);
    return duplicate.id;
  }

  private async nearby(userId: string, own: Movement) {
    const rows = await this.prisma.expense.findMany({
      where: { userId, trashedAt: null, source: 'sms', direction: { in: ['spent', 'received'] }, amountMinor: own.amountMinor, currency: own.currency, occurredAt: this.window(own) },
      select: movementFields,
    });
    return rows.map((row) => this.movementOf(row));
  }

  private async joinTransfer(userId: string, side: MessageDirection | null, own: Movement, input: CreateExpenseDto) {
    if (input.direction !== 'transfer' || !input.accountId || !input.toAccountId) return null;
    const counterpart = transferCounterpart(side, input.accountId, input.toAccountId, own, await this.nearby(userId, own));
    if (!counterpart) return null;
    await this.spending.update(userId, counterpart, { title: input.title, direction: 'transfer', accountId: input.accountId, toAccountId: input.toAccountId, ...(input.kind ? { kind: input.kind } : {}) });
    return counterpart;
  }

  private async payCard(userId: string, message: CapturedMessage, suggestion: Suggestion, accounts: Pick<MoneyAccount, 'id' | 'kind' | 'fundedByAccountId'>[], spentOn: string) {
    const card = paysCard(suggestion);
    if (!card && !leavesAccount(suggestion)) return undefined;
    const creditCards = new Set(accounts.filter((account) => account.kind === 'credit_card').map((account) => account.id));
    const own = { accountId: suggestion.accountId!, amountMinor: suggestion.amountMinor!, currency: suggestion.currency!, occurredAt: message.receivedAt };
    if (card && !creditCards.has(own.accountId)) return undefined;
    const at = message.receivedAt.getTime();
    const window = { gte: new Date(at - payoffWindowMs), lte: new Date(at + payoffWindowMs) };
    const [recorded, waiting] = await Promise.all([
      this.prisma.expense.findMany({
        where: { userId, trashedAt: null, source: 'sms', occurredAt: window, ...(card ? { direction: 'spent', kind: 'transfer' } : { direction: 'transfer', kind: 'card_payment' }) },
        select: { id: true, accountId: true, toAccountId: true, amountMinor: true, currency: true, occurredAt: true, _count: { select: { captures: true } } },
      }),
      this.prisma.capturedMessage.findMany({ where: { userId, status: 'review', receivedAt: window, id: { not: message.id } }, select: { id: true, receivedAt: true, suggestion: true } }),
    ]);
    const sides = [
      ...recorded.flatMap((row) => {
        const accountId = card ? row.accountId : row._count.captures === 1 ? row.toAccountId : null;
        return accountId ? [{ id: row.id, expense: true, accountId, amountMinor: row.amountMinor, currency: row.currency, occurredAt: row.occurredAt! }] : [];
      }),
      ...waiting.flatMap((row) => {
        const other = openSuggestion(this.box, row.suggestion);
        const fits = card ? leavesAccount(other) : paysCard(other) && !!other.accountId && creditCards.has(other.accountId);
        return fits && other.accountId && other.amountMinor && other.currency
          ? [{ id: row.id, expense: false, accountId: other.accountId, amountMinor: other.amountMinor, currency: other.currency, occurredAt: row.receivedAt }]
          : [];
      }),
    ];
    const match = payoffMatch(own, sides);
    const payment = { title: 'Card payment', direction: 'transfer', kind: 'card_payment' } as const;
    if (match?.expense) {
      await this.spending.update(
        userId,
        match.id,
        card ? { ...payment, accountId: match.accountId, toAccountId: own.accountId } : { accountId: own.accountId, amountMinor: own.amountMinor, currency: own.currency },
      );
      await this.prisma.capturedMessage.update({ where: { id: message.id }, data: { status: 'recorded', expenseId: match.id } });
      this.changes.notify('spending', { userId });
      return match.id;
    }
    const fundedBy = card ? (accounts.find((account) => account.id === own.accountId)?.fundedByAccountId ?? null) : null;
    const [from, to] = card ? [match?.accountId ?? fundedBy, own.accountId] : [own.accountId, match?.accountId];
    if (!from || !to) return card ? null : undefined;
    const debit = card ? (match ?? own) : own;
    const expenseId = await this.record(userId, message, { ...payment, spentOn, category: 'other', amountMinor: Number(debit.amountMinor), currency: debit.currency, accountId: from, toAccountId: to });
    if (match) await this.prisma.capturedMessage.update({ where: { id: match.id }, data: { status: 'recorded', expenseId } });
    return expenseId;
  }

  private async learn(userId: string, message: CapturedMessage, input: CreateExpenseDto) {
    const suggestion = openSuggestion(this.box, message.suggestion);
    if (input.direction === 'transfer') {
      if (input.accountId && input.toAccountId) await this.senderRules.learnTransfer(userId, message.sender, input.accountId, input.toAccountId);
      return;
    }
    if (suggestion.merchant) {
      await this.categories.saveRule(userId, { match: suggestion.merchant.toLowerCase(), rename: input.title, category: input.direction === 'received' ? null : (input.category ?? null) });
    }
    if (input.accountId && input.accountId !== suggestion.accountId) await this.senderRules.learnAccount(userId, message.sender, input.accountId, input.cardDigits);
  }

  private async report(userId: string, message: CapturedMessage, input: CreateExpenseDto, expenseId: string) {
    const suggestion = openSuggestion(this.box, message.suggestion);
    const { kind } = await this.prisma.expense.findUniqueOrThrow({ where: { id: expenseId }, select: { kind: true } });
    const stored = reportOf(
      message.sender,
      this.box.open(message.textSealed!),
      {
        direction: suggestion.direction,
        movement: suggestion.movement ?? null,
        amount: toMajor(suggestion.amountMinor, suggestion.currency),
        currency: suggestion.currency,
        cardDigits: suggestion.cardDigits,
        merchant: suggestion.merchant,
        available: toMajor(suggestion.availableMinor, suggestion.currency),
        occurredOn: suggestion.occurredOn ?? null,
      },
      {
        direction: input.direction ?? 'spent',
        movement: kind,
        amount: toMajor(input.amountMinor, input.currency)!,
        currency: input.currency,
        cardDigits: input.cardDigits ?? null,
        category: input.category ?? null,
      },
      [input.title, input.merchant],
    );
    const data = { ...stored, parsed: { ...stored.parsed }, corrected: { ...stored.corrected }, parserVersion: message.parserVersion, templateId: message.templateId };
    await this.prisma.parserReport.upsert({ where: { captureId: message.id }, create: { userId, captureId: message.id, ...data }, update: data });
  }

  private async reportBalance(accountId: string, availableMinor: number, at: Date) {
    const [account, newer] = await Promise.all([
      this.prisma.moneyAccount.findUniqueOrThrow({ where: { id: accountId } }),
      this.prisma.accountBalance.count({ where: { accountId, source: 'sms', recordedAt: { gt: at } } }),
    ]);
    if (account.kind === 'credit_card' && account.creditLimitMinor === null) return;
    const balanceMinor = account.kind === 'credit_card' ? availableMinor - Number(account.creditLimitMinor) : availableMinor;
    await this.prisma.moneyAccount.update({
      where: { id: accountId },
      data: { ...(newer ? {} : { balanceMinor, balanceAt: new Date() }), balances: { create: { balanceMinor, source: 'sms', recordedAt: at } } },
    });
  }

  private async knownCategory(userId: string, merchant: string) {
    const known = await this.prisma.expense.findFirst({
      where: { userId, trashedAt: null, merchant: { equals: merchant, mode: 'insensitive' }, direction: { in: ['spent', 'refund'] } },
      orderBy: { createdAt: 'desc' },
      select: { category: true },
    });
    return known?.category ?? null;
  }
}
