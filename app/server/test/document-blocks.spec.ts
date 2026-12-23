import { describe, expect, it } from 'vitest';
import * as Y from 'yjs';
import { applyOps, readDocument, readOps, type DocumentNode } from '../src/notes/document-blocks';

const paragraph = (id: string, ...content: DocumentNode[]): DocumentNode => ({ type: 'paragraph', attrs: { id }, ...(content.length ? { content } : {}) });
const text = (value: string, ...marks: NonNullable<DocumentNode['marks']>): DocumentNode => ({ type: 'text', text: value, ...(marks.length ? { marks } : {}) });
const container = (type: string, id: string, ...content: DocumentNode[]): DocumentNode => ({ type, attrs: { id }, content });

const change = (document: Y.Doc, ...ops: unknown[]) => applyOps(document, readOps(ops));
const blocks = (document: Y.Doc) => readDocument(document).blocks;

function page(...nodes: DocumentNode[]) {
  const document = new Y.Doc();
  change(document, ...nodes.map((node, index) => ({ op: 'insert', after: index ? nodes[index - 1]!.attrs!.id : null, node })));
  return document;
}

const everything: DocumentNode[] = [
  { type: 'heading', attrs: { id: 'h', level: 2, textAlign: 'center' }, content: [text('Title')] },
  paragraph(
    'p',
    text('bold ', { type: 'bold' }),
    text('linked', { type: 'link', attrs: { href: 'https://example.com', class: null } }, { type: 'comment', attrs: { id: 'c1' } }),
    { type: 'mention', attrs: { id: 'item', label: 'Plan', mentionSuggestionChar: '[[' } },
    { type: 'hardBreak' },
    text(' tail', { type: 'textStyle', attrs: { color: '#ff0000' } }),
  ),
  container('taskList', 'tasks', container('taskItem', 'task', paragraph('task-text', text('Milk')))),
  container('table', 'table', { type: 'tableRow', content: [{ type: 'tableCell', attrs: { colspan: 1, rowspan: 1 }, content: [paragraph('cell', text('1'))] }] }),
  { type: 'somethingNewer', attrs: { id: 'new', shape: { sides: 3 }, on: false }, content: [{ type: 'inner', content: [text('kept', { type: 'newerMark', attrs: { level: 4 } })] }] },
];

describe('page blocks', () => {
  it('reads back every node, attribute and mark it was given, including kinds it does not know', () => {
    const document = page(...everything);
    const copy = new Y.Doc();
    Y.applyUpdate(copy, Y.encodeStateAsUpdate(document));

    expect(blocks(copy)).toEqual(everything);
    expect(readDocument(copy).revision).toBe(readDocument(document).revision);
  });

  it('sets, inserts, moves and deletes blocks at any depth and changes the revision', () => {
    const document = page(
      paragraph('a', text('A')),
      container('taskList', 'list', container('taskItem', 'one', paragraph('one-text', text('one'))), container('taskItem', 'two', paragraph('two-text', text('two')))),
      container('details', 'toggle', { type: 'detailsSummary', content: [text('More')] }, { type: 'detailsContent', content: [paragraph('inside', text('in'))] }),
    );
    const before = readDocument(document).revision;

    change(
      document,
      { op: 'set', id: 'one-text', node: { type: 'heading', attrs: { level: 3 }, content: [text('now a heading')] } },
      { op: 'insert', parent: 'list', after: 'two', node: container('taskItem', 'three', paragraph('three-text', text('three'))) },
      { op: 'insert', parent: 'toggle', after: null, node: paragraph('first', text('first')) },
      { op: 'move', id: 'a', after: 'inside' },
      { op: 'delete', id: 'two' },
      { op: 'delete', id: 'first' },
      { op: 'set', id: 'toggle', node: { type: 'details', attrs: { open: true }, content: [{ type: 'detailsSummary', content: [text('Less')] }, { type: 'detailsContent', content: [paragraph('inside', text('in')), paragraph('a', text('A'))] }] } },
    );

    expect(blocks(document)).toEqual([
      container('taskList', 'list', container('taskItem', 'one', { type: 'heading', attrs: { id: 'one-text', level: 3 }, content: [text('now a heading')] }), container('taskItem', 'three', paragraph('three-text', text('three')))),
      { type: 'details', attrs: { id: 'toggle', open: true }, content: [{ type: 'detailsSummary', content: [text('Less')] }, { type: 'detailsContent', content: [paragraph('inside', text('in')), paragraph('a', text('A'))] }] },
    ]);
    expect(readDocument(document).revision).not.toBe(before);
  });

  it('gives new blocks an id and removes lists that are left empty', () => {
    const document = page(container('bulletList', 'list', container('listItem', 'item', paragraph('only', text('x')))), paragraph('end'));

    change(document, { op: 'delete', id: 'only' }, { op: 'insert', after: null, node: { type: 'paragraph' } });

    expect(blocks(document)).toEqual([{ type: 'paragraph', attrs: { id: expect.any(String) } }, paragraph('end')]);
  });

  it('keeps a concurrent edit to text it only changes in part', () => {
    const document = page(paragraph('p', text('Buy milk today 🥛')));
    const elsewhere = new Y.Doc();
    Y.applyUpdate(elsewhere, Y.encodeStateAsUpdate(document));
    const shared = (elsewhere.getXmlFragment('default').get(0) as Y.XmlElement).get(0) as Y.XmlText;

    change(document, { op: 'set', id: 'p', node: paragraph('p', text('Buy '), text('oat', { type: 'bold' }), text(' milk today 🥛')) });
    shared.insert(shared.length, ' and eggs');
    Y.applyUpdate(document, Y.encodeStateAsUpdate(elsewhere));

    expect(blocks(document)).toEqual([paragraph('p', text('Buy '), text('oat', { type: 'bold' }), text(' milk today 🥛 and eggs'))]);
  });

  it('refuses unknown blocks, repeated ids, misplaced blocks and unreadable changes', () => {
    const document = page(paragraph('a', text('A')), container('bulletList', 'list', container('listItem', 'item', paragraph('p'))));

    expect(() => change(document, { op: 'delete', id: 'gone' })).toThrow('This page changed');
    expect(() => change(document, { op: 'insert', after: 'gone', node: paragraph('b') })).toThrow('This page changed');
    expect(() => change(document, { op: 'insert', after: null, node: paragraph('a') })).toThrow('This page changed');
    expect(() => change(document, { op: 'insert', parent: 'list', after: null, node: paragraph('b') })).toThrow('A block cannot go there');
    expect(() => change(document, { op: 'move', id: 'item', after: null })).toThrow('A block cannot go there');
    expect(() => readOps([{ op: 'rename', id: 'a' }])).toThrow('set, insert, move or delete');
    expect(() => readOps([{ op: 'set', id: 'a', node: { type: 'text', text: 'loose' } }])).toThrow('could not be read');
    expect(() => readOps([{ op: 'insert', node: paragraph('b') }])).toThrow('which block');
  });
});
