import { BadRequestException, ConflictException } from '@nestjs/common';
import { createHash, randomUUID } from 'node:crypto';
import { isDeepStrictEqual } from 'node:util';
import * as Y from 'yjs';
import { fillBlockIds } from './block-ids';

export interface DocumentMark {
  type: string;
  attrs?: Record<string, unknown>;
}

export interface DocumentNode {
  type: string;
  attrs?: Record<string, unknown>;
  content?: DocumentNode[];
  text?: string;
  marks?: DocumentMark[];
}

export type DocumentOp =
  | { op: 'set'; id: string; node: DocumentNode }
  | { op: 'insert'; parent?: string; after: string | null; node: DocumentNode }
  | { op: 'move'; id: string; parent?: string; after: string | null }
  | { op: 'delete'; id: string };

interface Segment {
  insert: string;
  attributes: Record<string, unknown>;
}

export type Parent = Y.XmlFragment | Y.XmlElement;

const maxDepth = 32;
export const listItems = new Map([
  ['bulletList', 'listItem'],
  ['orderedList', 'listItem'],
  ['taskList', 'taskItem'],
]);
const inlineOnly = new Set(['paragraph', 'heading', 'codeBlock', 'table', 'tableRow', 'columns']);
const prunedWhenEmpty = new Set([...listItems.keys(), ...listItems.values()]);
const keptWithParagraph = new Set(['blockquote', 'callout', 'column', 'detailsContent', 'tableCell', 'tableHeader']);

const changedPage = () => new ConflictException('This page changed. Reload it and try again.');
const unreadableBlock = () => new BadRequestException('That block could not be read');
const isRecord = (value: unknown): value is Record<string, unknown> => typeof value === 'object' && value !== null && !Array.isArray(value);
const isName = (value: unknown): value is string => typeof value === 'string' && /^[A-Za-z][\w-]{0,63}$/.test(value);
const elementsOf = (parent: Parent) => parent.toArray().filter((child): child is Y.XmlElement => child instanceof Y.XmlElement);
const markName = (key: string) => key.replace(/--[A-Za-z0-9+/=]{8}$/, '');

function readNode(value: unknown, depth = 0): DocumentNode {
  if (!isRecord(value) || depth > maxDepth || !isName(value.type) || (value.attrs !== undefined && !isRecord(value.attrs))) throw unreadableBlock();
  if (value.type === 'text') {
    const marks = value.marks ?? [];
    if (typeof value.text !== 'string' || !value.text || !Array.isArray(marks) || !marks.every((mark) => isRecord(mark) && isName(mark.type) && (mark.attrs === undefined || isRecord(mark.attrs)))) throw unreadableBlock();
    return { type: 'text', text: value.text, marks: marks as DocumentMark[] };
  }
  if (value.content !== undefined && !Array.isArray(value.content)) throw unreadableBlock();
  return { type: value.type, attrs: value.attrs as Record<string, unknown> | undefined, content: (value.content as unknown[] | undefined)?.map((child) => readNode(child, depth + 1)) };
}

function readBlock(value: unknown) {
  const node = readNode(value);
  if (node.type === 'text') throw unreadableBlock();
  return node;
}

export function readOps(ops: unknown[]) {
  return ops.map((value): DocumentOp => {
    const { op, id, parent, after, node } = isRecord(value) ? value : {};
    const place = () => {
      if ((parent !== undefined && typeof parent !== 'string') || (after !== null && typeof after !== 'string')) throw new BadRequestException('Say which block to put it after, or null to put it first');
      return { parent, after };
    };
    if (op === 'insert') return { op, ...place(), node: readBlock(node) };
    if (typeof id === 'string') {
      if (op === 'set') return { op, id, node: readBlock(node) };
      if (op === 'move') return { op, id, ...place() };
      if (op === 'delete') return { op, id };
    }
    throw new BadRequestException('Each change is a set, insert, move or delete of a block');
  });
}

function marksOf(attributes: Record<string, unknown>) {
  return Object.entries(attributes).map(([key, attrs]) => {
    const type = markName(key);
    return isRecord(attrs) && Object.keys(attrs).length ? { type, attrs } : { type };
  });
}

function nodesOf(node: Y.XmlElement | Y.XmlText | Y.XmlHook): DocumentNode[] {
  if (node instanceof Y.XmlText) {
    return (node.toDelta() as { insert: unknown; attributes?: Record<string, unknown> }[]).flatMap(({ insert, attributes }) => {
      if (typeof insert !== 'string' || !insert) return [];
      return [attributes && Object.keys(attributes).length ? { type: 'text', text: insert, marks: marksOf(attributes) } : { type: 'text', text: insert }];
    });
  }
  if (!(node instanceof Y.XmlElement)) return [];
  const attrs = node.getAttributes() as Record<string, unknown>;
  const content = node.toArray().flatMap(nodesOf);
  return [{ type: node.nodeName, ...(Object.keys(attrs).length ? { attrs } : {}), ...(content.length ? { content } : {}) }];
}

export function readDocument(document: Y.Doc) {
  const blocks = document.getXmlFragment('default').toArray().flatMap(nodesOf);
  return { revision: createHash('sha256').update(JSON.stringify(blocks)).digest('base64url'), blocks };
}

function segmentsOf(run: DocumentNode[], known: Map<string, string>): Segment[] {
  return run.map((node) => ({
    insert: node.text!,
    attributes: Object.fromEntries(
      (node.marks ?? []).map(({ type, attrs = {} }) => {
        const value = JSON.stringify([type, attrs]);
        return [known.get(value) ?? (type === 'comment' ? `${type}--${createHash('sha256').update(value).digest('base64').slice(0, 8)}` : type), attrs];
      }),
    ),
  }));
}

function runsOf(nodes: DocumentNode[]) {
  const runs: (DocumentNode | DocumentNode[])[] = [];
  for (const node of nodes) {
    const last = runs.at(-1);
    if (node.type !== 'text') runs.push(node);
    else if (Array.isArray(last)) last.push(node);
    else runs.push([node]);
  }
  return runs;
}

export function build(run: DocumentNode | DocumentNode[]): Y.XmlElement | Y.XmlText {
  if (Array.isArray(run)) {
    const text = new Y.XmlText();
    text.applyDelta(segmentsOf(run, new Map()));
    return text;
  }
  const element = new Y.XmlElement(run.type);
  for (const [key, value] of Object.entries(run.attrs ?? {})) if (value !== null) element.setAttribute(key, value as never);
  element.insert(0, runsOf(run.content ?? []).map(build));
  return element;
}

const splitsPair = (text: string, at: number) => /[\uD800-\uDBFF]/.test(text.charAt(at - 1));

export function sharedEnds(current: ArrayLike<string>, next: ArrayLike<string>) {
  const most = Math.min(current.length, next.length);
  let start = 0;
  while (start < most && current[start] === next[start]) start += 1;
  let end = 0;
  while (end < most - start && current[current.length - 1 - end] === next[next.length - 1 - end]) end += 1;
  return { start, end };
}

export function replaceText(text: Y.XmlText, next: string) {
  const delta = text.toDelta() as Segment[];
  const current = delta.map((part) => part.insert).join('');
  let { start, end } = sharedEnds(current, next);
  if (splitsPair(current, start)) start -= 1;
  if (end && splitsPair(current, current.length - end)) end -= 1;
  const removed = current.length - start - end;
  let length = 0;
  const near = delta.find((part) => (length += part.insert.length) > (removed || !start ? start : start - 1));
  if (removed) text.delete(start, removed);
  if (next.length > start + end) text.insert(start, next.slice(start, next.length - end), near?.attributes ?? {});
}

function editText(text: Y.XmlText, run: DocumentNode[]) {
  const keys = (text.toDelta() as Segment[]).flatMap((part) => Object.entries(part.attributes ?? {}));
  const segments = segmentsOf(run, new Map(keys.map(([key, attrs]) => [JSON.stringify([markName(key), attrs]), key])));
  replaceText(text, segments.map((segment) => segment.insert).join(''));
  const cleared = Object.fromEntries(keys.map(([key]) => [key, null]));
  text.applyDelta(segments.map((segment) => ({ retain: segment.insert.length, attributes: { ...cleared, ...segment.attributes } })));
}

function update(element: Y.XmlElement, node: DocumentNode) {
  const current = element.getAttributes() as Record<string, unknown>;
  const wanted: Record<string, unknown> = { ...node.attrs, id: current.id };
  for (const key of Object.keys(current)) if (wanted[key] === null || wanted[key] === undefined) element.removeAttribute(key);
  for (const [key, value] of Object.entries(wanted)) if (value !== null && value !== undefined && !isDeepStrictEqual(current[key], value)) element.setAttribute(key, value as never);
  const children = element.toArray();
  const runs = runsOf(node.content ?? []);
  const sameShape =
    children.length === runs.length &&
    runs.every((run, index) => {
      const child = children[index];
      if (Array.isArray(run)) return child instanceof Y.XmlText;
      return child instanceof Y.XmlElement && child.nodeName === run.type && (run.attrs?.id ?? child.getAttribute('id')) === child.getAttribute('id');
    });
  if (sameShape) {
    runs.forEach((run, index) => (Array.isArray(run) ? editText(children[index] as Y.XmlText, run) : update(children[index] as Y.XmlElement, run)));
    return;
  }
  element.delete(0, children.length);
  element.insert(0, runs.map(build));
}

function find(parent: Parent, id: string): Y.XmlElement | undefined {
  for (const child of elementsOf(parent)) {
    const found = child.getAttribute('id') === id ? child : find(child, id);
    if (found) return found;
  }
  return undefined;
}

function block(fragment: Y.XmlFragment, id: string) {
  const found = find(fragment, id);
  if (!found) throw changedPage();
  return found;
}

const indexIn = (parent: Parent, child: Y.XmlElement) => parent.toArray().indexOf(child);

function assertFits(parent: Parent, type: string) {
  const container = parent instanceof Y.XmlElement ? parent.nodeName : undefined;
  const item = container && listItems.get(container);
  const fits = item ? type === item : type !== 'listItem' && type !== 'taskItem' && !(container && inlineOnly.has(container));
  if (!fits) throw new BadRequestException('A block cannot go there');
}

function place(fragment: Y.XmlFragment, parentId: string | undefined, after: string | null, type: string, node: () => Y.XmlElement) {
  let parent: Parent | undefined;
  if (parentId !== undefined) {
    const named = block(fragment, parentId);
    parent = named.nodeName === 'details' ? elementsOf(named).find((child) => child.nodeName === 'detailsContent') ?? named : named;
  }
  let index = 0;
  if (after !== null) {
    const sibling = block(fragment, after);
    const around = sibling.parent as Parent;
    if (parent && around !== parent) throw changedPage();
    parent = around;
    index = indexIn(parent, sibling) + 1;
  }
  parent ??= fragment;
  assertFits(parent, type);
  parent.insert(index, [node()]);
}

function remove(element: Y.XmlElement) {
  const parent = element.parent as Parent;
  parent.delete(indexIn(parent, element), 1);
  return parent;
}

function tidy(parent: Parent) {
  if (!(parent instanceof Y.XmlElement) || parent.length > 0) return;
  if (prunedWhenEmpty.has(parent.nodeName)) tidy(remove(parent));
  else if (keptWithParagraph.has(parent.nodeName)) parent.insert(0, [new Y.XmlElement('paragraph')]);
}

function idsOf(node: DocumentNode): unknown[] {
  return [node.attrs?.id, ...(node.content ?? []).flatMap(idsOf)];
}

export function applyOps(document: Y.Doc, ops: DocumentOp[]) {
  const fragment = document.getXmlFragment('default');
  for (const op of ops) {
    if (op.op === 'insert') {
      if (idsOf(op.node).some((id) => typeof id === 'string' && find(fragment, id))) throw changedPage();
      place(fragment, op.parent, op.after, op.node.type, () => build(op.node) as Y.XmlElement);
    } else {
      const element = block(fragment, op.id);
      if (op.op === 'delete') {
        tidy(remove(element));
      } else if (op.op === 'move') {
        const moved = element.clone() as Y.XmlElement;
        const source = remove(element);
        place(fragment, op.parent, op.after, moved.nodeName, () => moved);
        tidy(source);
      } else if (op.node.type === element.nodeName) {
        update(element, op.node);
      } else {
        const parent = element.parent as Parent;
        assertFits(parent, op.node.type);
        const index = indexIn(parent, element);
        parent.delete(index, 1);
        parent.insert(index, [build({ ...op.node, attrs: { ...op.node.attrs, id: op.id } }) as Y.XmlElement]);
      }
    }
    fillBlockIds(fragment, randomUUID());
  }
}
