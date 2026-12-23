import { randomUUID } from 'node:crypto';
import * as Y from 'yjs';
import { fillBlockIds } from './block-ids';
import { build, listItems, replaceText, sharedEnds, type DocumentNode, type Parent } from './document-blocks';
import { textOf } from './document-text';

interface Line {
  text: string;
  block: Y.XmlElement;
  leaf?: Y.XmlText;
  multiline: boolean;
  next: string[];
}

const exactLimit = 4_000_000;
const likenessLimit = 250_000;
const textBlocks = new Set(['paragraph', 'heading', 'codeBlock', 'detailsSummary']);
const neverRemoved = new Set(['column', 'detailsContent', 'detailsSummary', 'tableCell', 'tableHeader']);
const itemTypes = new Set(listItems.values());

const isList = (node: unknown): node is Y.XmlElement => node instanceof Y.XmlElement && listItems.has(node.nodeName);
const isItem = (node: unknown): node is Y.XmlElement => node instanceof Y.XmlElement && itemTypes.has(node.nodeName);
const paragraph = (text: string): DocumentNode => ({ type: 'paragraph', content: text ? [{ type: 'text', text }] : [] });

function linesOf(parent: Parent): Line[] {
  if (parent instanceof Y.XmlElement && !parent.length && textBlocks.has(parent.nodeName)) return [{ text: '', block: parent, multiline: false, next: [] }];
  return parent.toArray().flatMap((child): Line[] => {
    if (child instanceof Y.XmlElement) return linesOf(child);
    if (!(child instanceof Y.XmlText) || !(parent instanceof Y.XmlElement)) return [];
    return textOf(child)
      .split('\n')
      .map((text, index, all) => ({ text, block: parent, leaf: child, multiline: parent.nodeName === 'codeBlock' || index < all.length - 1, next: text.trim() ? [] : [text] }));
  });
}

function likeness(before: string, after: string) {
  const { start, end } = sharedEnds(before, after);
  return 0.01 + (start + end) / Math.max(before.length, after.length);
}

function align(rows: number, columns: number, score: (row: number, column: number) => number) {
  const best = new Float64Array((rows + 1) * (columns + 1));
  const at = (row: number, column: number) => row * (columns + 1) + column;
  for (let row = rows - 1; row >= 0; row -= 1) {
    for (let column = columns - 1; column >= 0; column -= 1) {
      best[at(row, column)] = Math.max(best[at(row + 1, column)]!, best[at(row, column + 1)]!, best[at(row + 1, column + 1)]! + score(row, column));
    }
  }
  const pairs: [number, number][] = [];
  for (let row = 0, column = 0; row < rows && column < columns; ) {
    const gained = score(row, column);
    if (gained && best[at(row, column)] === best[at(row + 1, column + 1)]! + gained) pairs.push([row++, column++]);
    else if (best[at(row, column)] === best[at(row + 1, column)]) row += 1;
    else column += 1;
  }
  return pairs;
}

function pairLines(before: string[], after: string[]) {
  const { start, end } = sharedEnds(before, after);
  const rows = before.length - end;
  const columns = after.length - end;
  const pairs = after.map((_, index) => (index < start ? index : index < columns ? undefined : index + rows - columns));
  const same = (rows - start) * (columns - start) > exactLimit ? [] : align(rows - start, columns - start, (row, column) => Number(before[start + row] === after[start + column]));
  let [row, column] = [start, start];
  for (const [nextRow, nextColumn] of [...same.map((pair) => [pair[0] + start, pair[1] + start] as const), [rows, columns] as const]) {
    const [height, width] = [nextRow - row, nextColumn - column];
    const alike = height * width > likenessLimit ? Array.from({ length: Math.min(height, width) }, (_, index) => [index, index] as const) : align(height, width, (down, across) => likeness(before[row + down]!, after[column + across]!));
    for (const [down, across] of alike) pairs[column + across] = row + down;
    if (nextColumn < columns) pairs[nextColumn] = nextRow;
    [row, column] = [nextRow + 1, nextColumn + 1];
  }
  return pairs;
}

function addItem(list: Y.XmlElement, after: Y.XmlElement | null, text: string) {
  const type = listItems.get(list.nodeName)!;
  const item = build({ type, attrs: type === 'taskItem' ? { checked: false } : {}, content: [paragraph(text)] }) as Y.XmlElement;
  list.insertAfter(after, [item]);
  return item.firstChild as Y.XmlElement;
}

function addBlock(parent: Parent, after: Y.XmlElement | null, text: string): Y.XmlElement {
  const next = after ? after.nextSibling : parent.firstChild;
  if (text && isList(next)) return addItem(next, null, text);
  if (isItem(parent) && !next) {
    const list = parent.parent as Y.XmlElement;
    if (text) return addItem(list, parent, text);
    if (!parent.nextSibling) return addBlock(list.parent as Parent, list, text);
  }
  const block = build(paragraph(text)) as Y.XmlElement;
  parent.insertAfter(after, [block]);
  return block;
}

function hasTextAfter(leaf: Y.XmlText) {
  let node = leaf.nextSibling;
  while (node && !(node instanceof Y.XmlText && node.length)) node = node.nextSibling;
  return node !== null;
}

function addLine(fragment: Y.XmlFragment, last: Line | undefined, text: string): Line {
  if (last?.leaf && last.multiline) {
    last.next.push(text);
    return last;
  }
  if (last?.leaf && hasTextAfter(last.leaf)) {
    const leaf = new Y.XmlText(text);
    last.block.insertAfter(last.leaf, [new Y.XmlElement('hardBreak'), leaf]);
    return { ...last, leaf };
  }
  const block =
    last?.block.nodeName === 'detailsSummary'
      ? addBlock(last.block.nextSibling as Y.XmlElement, null, text)
      : addBlock(last ? (last.block.parent as Parent) : fragment, last?.block ?? null, text);
  return { text, block, leaf: (block.firstChild as Y.XmlText | null) ?? undefined, multiline: false, next: [] };
}

function prune(parent: Parent, gone: Set<unknown>): boolean {
  const emptied = parent.toArray().map((child) => gone.has(child) || (child instanceof Y.XmlElement && prune(child, gone)));
  if (!emptied.includes(true)) return false;
  if (!emptied.includes(false) && parent instanceof Y.XmlElement && !neverRemoved.has(parent.nodeName)) return true;
  for (let start = emptied.length; start > 0; start -= 1) {
    const end = start;
    while (emptied[start - 1]) start -= 1;
    if (start < end) parent.delete(start, end - start);
  }
  if (!(parent instanceof Y.XmlElement) || parent.nodeName === 'detailsSummary') return false;
  if (!parent.length || (isItem(parent) && (parent.firstChild as Y.XmlElement).nodeName !== 'paragraph')) parent.insert(0, [new Y.XmlElement('paragraph')]);
  return false;
}

function rewrite(fragment: Y.XmlFragment, text: string) {
  const lines = linesOf(fragment);
  const written = lines.filter((line) => line.text.trim());
  const shown = written.map((line, index) => (index ? line.text.trimEnd() : line.text.trim()));
  const wanted = text.trim().split(/\r?\n/).map((line) => line.trimEnd());
  const pairs = pairLines(shown, wanted.filter(Boolean)).values();
  let last: Line | undefined;
  let passed = 0;
  for (const line of wanted) {
    const pair = line ? pairs.next().value : undefined;
    const blank = !line && !lines[passed]?.text.trim() ? lines[passed] : undefined;
    const found = pair === undefined ? blank : written[pair];
    if (found) {
      last = found;
      passed = lines.indexOf(found, passed) + 1;
      if (pair !== undefined) found.next = [found.text.replace(shown[pair]!, () => line)];
    } else if (line || last) {
      last = addLine(fragment, last, line);
    }
  }
  const texts = new Map<Y.XmlText, string[]>();
  for (const { leaf, next } of lines) {
    if (!leaf) continue;
    const kept = texts.get(leaf) ?? [];
    kept.push(...next);
    texts.set(leaf, kept);
  }
  const gone = new Set<unknown>();
  for (const [leaf, kept] of texts) {
    const next = kept.join('\n');
    if (next.trim() || !textOf(leaf).trim()) {
      replaceText(leaf, next);
    } else {
      gone.add(leaf);
      const lineBreak = [leaf.prevSibling, leaf.nextSibling].find((node) => node instanceof Y.XmlElement && node.nodeName === 'hardBreak' && !gone.has(node));
      if (lineBreak) gone.add(lineBreak);
    }
  }
  prune(fragment, gone);
  fillBlockIds(fragment, randomUUID());
}

export function setText(document: Y.Doc, text: string) {
  document.transact(() => rewrite(document.getXmlFragment('default'), text));
}
