import { BadRequestException, ConflictException, Injectable, NotFoundException } from '@nestjs/common';
import { MoneyAccount, Prisma } from '@prisma/client';
import { ChangesService } from '../changes/changes.service';
import { convertMinor, ExchangeRatesService, RateTable } from '../exchange-rates/exchange-rates.service';
import { PrismaService } from '../prisma/prisma.service';
import { dateText, dayMs } from '../recurrence/dates';
import { CreateAccountDto, CreateCardDto, UpdateAccountDto, UpdateCardDto } from './dto/accounts.dto';

const historyDays = 90;
const cardFields = { id: true, last4: true, network: true, kind: true, label: true } satisfies Prisma.CardSelect;

export interface AccountFlow {
  amountMinor: bigint;
  currency: string;
  direction: string;
  accountId: string | null;
  toAccountId: string | null;
  createdAt: Date;
  occurredAt: Date | null;
  spentOn: Date;
  source: string;
}

export const givenBalance = { OR: [{ source: { not: 'manual' } }, { balanceMinor: { not: 0 } }] } satisfies Prisma.AccountBalanceWhereInput;

export const cardKindOf = (accountKind: string) => (accountKind === 'credit_card' ? 'credit' : accountKind === 'prepaid' ? 'prepaid' : 'debit');

export const flowSign = (accountId: string, flow: Pick<AccountFlow, 'direction' | 'accountId' | 'toAccountId'>) =>
  flow.accountId === accountId ? (flow.direction === 'received' || flow.direction === 'refund' ? 1 : -1) : flow.toAccountId === accountId ? 1 : 0;

type AnchoredAccount = Pick<MoneyAccount, 'id' | 'currency' | 'balanceMinor' | 'balanceAt'> & { knownAt?: Date };

function movedAfterBalance({ balanceAt, knownAt }: AnchoredAccount, flow: AccountFlow) {
  const movedAt = flow.occurredAt ?? (flow.source === 'import' ? flow.spentOn : null);
  return movedAt && knownAt && movedAt.getTime() !== knownAt.getTime() ? movedAt > knownAt : flow.createdAt > balanceAt;
}

export function balanceOf(account: AnchoredAccount, flows: AccountFlow[], rates: RateTable) {
  const missing = new Set<string>();
  let balanceMinor = Number(account.balanceMinor);
  for (const flow of flows) {
    const sign = flowSign(account.id, flow);
    if (!sign || !movedAfterBalance(account, flow)) continue;
    const amount = flow.currency === account.currency ? Number(flow.amountMinor) : convertMinor(Number(flow.amountMinor), flow.currency, account.currency, rates, dateText(flow.spentOn));
    if (amount === null) missing.add(flow.currency);
    else balanceMinor += sign * amount;
  }
  return { balanceMinor, missing: [...missing].sort() };
}

@Injectable()
export class AccountsService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly rates: ExchangeRatesService,
    private readonly changes: ChangesService,
  ) {}

  async list(userId: string) {
    return this.balances(await this.prisma.moneyAccount.findMany({ where: { userId }, orderBy: [{ position: 'asc' }, { createdAt: 'asc' }] }));
  }

  async shownCurrency(userId: string) {
    const oldest = { orderBy: { createdAt: 'asc' }, take: 1, select: { currency: true } } as const;
    const { homeCurrency, spendingPlan, budgets, moneyAccounts, expenses, assets } = await this.prisma.user.findUniqueOrThrow({
      where: { id: userId },
      select: { homeCurrency: true, spendingPlan: { select: { currency: true } }, budgets: oldest, moneyAccounts: oldest, expenses: { ...oldest, where: { trashedAt: null } }, assets: oldest },
    });
    return homeCurrency ?? spendingPlan?.currency ?? [...budgets, ...moneyAccounts, ...expenses, ...assets][0]?.currency ?? 'EGP';
  }

  async cards(userId: string) {
    const [owned, paid] = await Promise.all([
      this.prisma.card.findMany({
        where: { account: { userId } },
        orderBy: [{ account: { position: 'asc' } }, { account: { createdAt: 'asc' } }, { position: 'asc' }],
        select: { last4: true, accountId: true },
      }),
      this.prisma.expense.findMany({
        where: { userId, trashedAt: null, cardDigits: { not: null } },
        distinct: ['cardDigits'],
        orderBy: { createdAt: 'desc' },
        select: { cardDigits: true, accountId: true },
      }),
    ]);
    const cards = new Map(paid.map((expense) => [expense.cardDigits!, expense.accountId]));
    for (const card of owned) cards.set(card.last4, card.accountId);
    return [...cards].map(([digits, accountId]) => ({ digits, accountId }));
  }

  async seenCards(userId: string) {
    const saved = await this.prisma.card.findMany({ where: { account: { userId } }, select: { last4: true } });
    const where = { userId, trashedAt: null, cardDigits: { not: null, notIn: saved.map((card) => card.last4) } } satisfies Prisma.ExpenseWhereInput;
    const [counts, latest] = await Promise.all([
      this.prisma.expense.groupBy({ by: ['cardDigits'], where, _count: { _all: true }, _max: { spentOn: true } }),
      this.prisma.expense.findMany({ where, distinct: ['cardDigits'], orderBy: { spentOn: 'desc' }, select: { cardDigits: true, accountId: true } }),
    ]);
    return counts
      .map((row) => ({
        digits: row.cardDigits!,
        accountId: latest.find((expense) => expense.cardDigits === row.cardDigits)?.accountId ?? null,
        transactions: row._count._all,
        lastSpentOn: row._max.spentOn!.toISOString().slice(0, 10),
      }))
      .sort((a, b) => b.lastSpentOn.localeCompare(a.lastSpentOn));
  }

  async forgetSeenCard(userId: string, digits: string) {
    if (!/^\d{4}$/.test(digits)) throw new BadRequestException('Card endings are the last 4 digits.');
    if (await this.prisma.card.count({ where: { last4: digits, account: { userId } } })) throw new ConflictException(`The card ending in ${digits} is saved on an account`);
    await this.prisma.expense.updateMany({ where: { userId, cardDigits: digits, cardId: null }, data: { cardDigits: null } });
    this.changes.notify('spending', { userId });
  }

  async create(userId: string, input: CreateAccountDto) {
    await this.assertFunding(userId, input.fundedByAccountId, null);
    const { cardDigits = [], senders = [], balanceMinor = 0, ...details } = input;
    const kind = input.kind ?? 'bank_current';
    const account = await this.prisma.moneyAccount.create({
      data: {
        ...details,
        userId,
        kind,
        senders: [...new Set(senders)],
        balanceMinor,
        position: await this.prisma.moneyAccount.count({ where: { userId } }),
        cards: { create: [...new Set(cardDigits)].map((last4, position) => ({ last4, position, kind: cardKindOf(kind) })) },
        balances: { create: { balanceMinor, source: 'manual' } },
      },
    });
    this.changes.notify('spending', { userId });
    return (await this.balances([account]))[0]!;
  }

  async update(userId: string, id: string, input: UpdateAccountDto) {
    const existing = await this.find(userId, id);
    await this.assertFunding(userId, input.fundedByAccountId, id);
    const { cardDigits, senders, balanceMinor, archived, ...details } = input;
    const account = await this.prisma.$transaction(async (transaction) => {
      if (cardDigits) {
        const digits = [...new Set(cardDigits)];
        await transaction.card.deleteMany({ where: { accountId: id, last4: { notIn: digits } } });
        for (const [position, last4] of digits.entries()) {
          await transaction.card.upsert({
            where: { accountId_last4: { accountId: id, last4 } },
            create: { accountId: id, last4, position, kind: cardKindOf(input.kind ?? existing.kind) },
            update: { position },
          });
        }
      }
      return transaction.moneyAccount.update({
        where: { id },
        data: {
          ...details,
          senders: senders && [...new Set(senders)],
          ...(archived === undefined ? {} : { archivedAt: archived ? (existing.archivedAt ?? new Date()) : null }),
          ...(balanceMinor === undefined ? {} : { balanceMinor, balanceAt: new Date(), balances: { create: { balanceMinor, source: 'manual' } } }),
        },
      });
    });
    this.changes.notify('spending', { userId });
    return (await this.balances([account]))[0]!;
  }

  async remove(userId: string, id: string) {
    const account = await this.find(userId, id);
    await this.prisma.moneyAccount.delete({ where: { id: account.id } });
    this.changes.notify('spending', { userId });
  }

  async reconcile(userId: string, id: string, balanceMinor: number) {
    const [before] = await this.balances([await this.find(userId, id)]);
    const account = await this.prisma.moneyAccount.update({
      where: { id },
      data: { balanceMinor, balanceAt: new Date(), balances: { create: { balanceMinor, source: 'reconcile' } } },
    });
    this.changes.notify('spending', { userId });
    return { account: (await this.balances([account]))[0]!, differenceMinor: balanceMinor - before!.balanceMinor };
  }

  async addCard(userId: string, accountId: string, input: CreateCardDto) {
    const account = await this.find(userId, accountId);
    await this.assertNewCard(accountId, input.last4);
    const card = await this.prisma.$transaction(async (transaction) => {
      const created = await transaction.card.create({
        data: {
          accountId,
          last4: input.last4,
          network: input.network ?? null,
          kind: input.kind ?? cardKindOf(account.kind),
          label: input.label || null,
          position: await transaction.card.count({ where: { accountId } }),
        },
        select: cardFields,
      });
      await transaction.expense.updateMany({ where: { accountId, cardDigits: input.last4, cardId: null }, data: { cardId: created.id } });
      return created;
    });
    this.changes.notify('spending', { userId });
    return card;
  }

  async updateCard(userId: string, id: string, input: UpdateCardDto) {
    const existing = await this.findCard(userId, id);
    if (input.last4 && input.last4 !== existing.last4) await this.assertNewCard(existing.accountId, input.last4);
    const card = await this.prisma.$transaction(async (transaction) => {
      if (input.last4 && input.last4 !== existing.last4) await transaction.expense.updateMany({ where: { cardId: id }, data: { cardDigits: input.last4 } });
      return transaction.card.update({
        where: { id },
        data: { last4: input.last4, network: input.network, kind: input.kind, label: input.label === undefined ? undefined : input.label || null },
        select: cardFields,
      });
    });
    this.changes.notify('spending', { userId });
    return card;
  }

  async removeCard(userId: string, id: string) {
    await this.findCard(userId, id);
    await this.prisma.card.delete({ where: { id } });
    this.changes.notify('spending', { userId });
  }

  private async findCard(userId: string, id: string) {
    const card = await this.prisma.card.findFirst({ where: { id, account: { userId } } });
    if (!card) throw new NotFoundException('Card not found');
    return card;
  }

  private async assertNewCard(accountId: string, last4: string) {
    if (await this.prisma.card.count({ where: { accountId, last4 } })) throw new ConflictException(`This account already has a card ending in ${last4}`);
  }

  private async find(userId: string, id: string) {
    const account = await this.prisma.moneyAccount.findFirst({ where: { id, userId } });
    if (!account) throw new NotFoundException('Account not found');
    return account;
  }

  private async assertFunding(userId: string, fundedByAccountId: string | null | undefined, accountId: string | null) {
    if (!fundedByAccountId) return;
    if (fundedByAccountId === accountId) throw new BadRequestException('An account cannot fund itself');
    if (!(await this.prisma.moneyAccount.count({ where: { id: fundedByAccountId, userId } }))) throw new BadRequestException('Choose one of your accounts');
  }

  async balances(accounts: MoneyAccount[]) {
    if (accounts.length === 0) return [];
    const ids = accounts.map((account) => account.id);
    const known = await this.prisma.accountBalance.groupBy({ by: ['accountId'], where: { accountId: { in: ids }, ...givenBalance }, _max: { recordedAt: true } });
    const anchored = accounts.map((account) => ({ ...account, knownAt: known.find((row) => row.accountId === account.id)?._max.recordedAt ?? undefined }));
    const [flows, cards, history, rates] = await Promise.all([
      this.prisma.expense.findMany({
        where: {
          trashedAt: null,
          OR: anchored.map(({ id, balanceAt, knownAt }) => ({
            AND: [{ OR: [{ accountId: id }, { toAccountId: id }] }, { OR: [{ createdAt: { gt: balanceAt } }, ...(knownAt ? [{ occurredAt: { gt: knownAt } }] : [])] }],
          })),
        },
        select: { amountMinor: true, currency: true, direction: true, accountId: true, toAccountId: true, createdAt: true, occurredAt: true, spentOn: true, source: true },
      }),
      this.prisma.card.findMany({ where: { accountId: { in: ids } }, orderBy: { position: 'asc' }, select: { ...cardFields, accountId: true } }),
      this.prisma.accountBalance.findMany({
        where: { accountId: { in: ids }, recordedAt: { gte: new Date(Date.now() - historyDays * dayMs) } },
        orderBy: { recordedAt: 'asc' },
        select: { accountId: true, balanceMinor: true, recordedAt: true, source: true },
      }),
      this.rates.table(),
    ]);
    return anchored.map((account) => ({
      id: account.id,
      name: account.name,
      kind: account.kind,
      currency: account.currency,
      institution: account.institution,
      handle: account.handle,
      fundedByAccountId: account.fundedByAccountId,
      colour: account.colour,
      icon: account.icon,
      archivedAt: account.archivedAt,
      cardDigits: cards.filter((card) => card.accountId === account.id).map((card) => card.last4),
      cards: cards.filter((card) => card.accountId === account.id),
      history: history
        .filter((row) => row.accountId === account.id)
        .map((row) => ({ at: row.recordedAt, balanceMinor: Number(row.balanceMinor), source: row.source })),
      senders: account.senders,
      creditLimitMinor: account.creditLimitMinor === null ? null : Number(account.creditLimitMinor),
      dueDay: account.dueDay,
      ...balanceOf(account, flows, rates.rates),
    }));
  }
}
