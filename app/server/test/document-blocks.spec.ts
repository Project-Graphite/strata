import { describe, expect, it } from 'vitest';
import * as Y from 'yjs';
import { applyOps, build, readDocument, readOps, type DocumentNode } from '../src/notes/document-blocks';
import { setText } from '../src/notes/document-lines';
import { documentText } from '../src/notes/document-text';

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

describe('page text', () => {
  const item = (type: string, id: string, ...content: DocumentNode[]) => container(type, id, paragraph(`${id}-text`, text(id)), ...content);
  const fresh = (type: string, value: string, attrs = {}): DocumentNode => ({ type, attrs: { id: expect.any(String), ...attrs }, content: [{ type: 'paragraph', attrs: { id: expect.any(String) }, content: [text(value)] }] });
  const line = (value: string): DocumentNode => ({ type: 'paragraph', attrs: { id: expect.any(String) }, content: [text(value)] });
  const image: DocumentNode = { type: 'image', attrs: { id: 'image', fileId: 'photo' } };

  it('changes only the words that differ and leaves the rest of the page as it is', () => {
    const document = page(...everything, image, paragraph('empty'));
    setText(document, documentText(document));
    expect(blocks(document)).toEqual([...everything, image, paragraph('empty')]);

    setText(document, documentText(document).replace('Milk', 'Oat milk').replace('linked', 'linked page'));

    const [heading, words, , ...rest] = everything;
    const [bold, linked, ...others] = words!.content!;
    expect(blocks(document)).toEqual([
      heading,
      { ...words, content: [bold, { ...linked, text: 'linked page' }, ...others] },
      container('taskList', 'tasks', container('taskItem', 'task', paragraph('task-text', text('Oat milk')))),
      ...rest,
      image,
      paragraph('empty'),
    ]);
  });

  it('gives a new line the kind of the line it follows', () => {
    const document = page(
      { type: 'heading', attrs: { id: 'shop', level: 2 }, content: [text('Shop')] },
      container('taskList', 'list', { ...item('taskItem', 'milk'), attrs: { id: 'milk', checked: true } }, item('taskItem', 'tea', container('bulletList', 'kinds', item('listItem', 'green')))),
      paragraph('empty'),
      { type: 'codeBlock', attrs: { id: 'code' }, content: [text('  one\n\n  two')] },
      container('details', 'toggle', { type: 'detailsSummary', content: [text('More')] }, { type: 'detailsContent', content: [paragraph('hidden', text('hidden'))] }),
      paragraph('address', text('Street'), { type: 'hardBreak' }, text('City')),
    );

    setText(document, ['Shop', 'eggs', 'milk', 'bread', 'tea', 'black', 'green', 'white', '  one', '  half', '  two', '  three', 'More', 'first', 'hidden', 'Street', 'Floor', 'City', '', 'Bye'].join('\n'));

    expect(blocks(document)).toEqual([
      { type: 'heading', attrs: { id: 'shop', level: 2 }, content: [text('Shop')] },
      container(
        'taskList',
        'list',
        fresh('taskItem', 'eggs', { checked: false }),
        { ...item('taskItem', 'milk'), attrs: { id: 'milk', checked: true } },
        fresh('taskItem', 'bread', { checked: false }),
        item('taskItem', 'tea', container('bulletList', 'kinds', fresh('listItem', 'black'), item('listItem', 'green'), fresh('listItem', 'white'))),
      ),
      paragraph('empty'),
      { type: 'codeBlock', attrs: { id: 'code' }, content: [text('  one\n  half\n\n  two\n  three')] },
      container('details', 'toggle', { type: 'detailsSummary', content: [text('More')] }, { type: 'detailsContent', content: [line('first'), paragraph('hidden', text('hidden'))] }),
      paragraph('address', text('Street'), { type: 'hardBreak' }, text('Floor'), { type: 'hardBreak' }, text('City')),
      { type: 'paragraph', attrs: { id: expect.any(String) } },
      line('Bye'),
    ]);
  });

  it('removes a block with its last line but never what has no text', () => {
    const cell = (...content: DocumentNode[]): DocumentNode => ({ type: 'tableCell', attrs: { colspan: 1, rowspan: 1 }, content });
    const document = page(
      container('bulletList', 'list', item('listItem', 'fruit', container('bulletList', 'inner', item('listItem', 'apple')))),
      container('callout', 'box', paragraph('note', text('note'))),
      container('table', 'table', { type: 'tableRow', content: [cell(paragraph('left', text('left'))), cell(paragraph('right', text('right')))] }),
      image,
      paragraph('ask', text('Ask '), { type: 'mention', attrs: { id: 'bob', label: 'Bob' } }),
      paragraph('address', text('Street'), { type: 'hardBreak' }, text('City')),
    );

    setText(document, 'apple\nright\nStreet');

    expect(blocks(document)).toEqual([
      container('bulletList', 'list', container('listItem', 'fruit', { type: 'paragraph', attrs: { id: expect.any(String) } }, container('bulletList', 'inner', item('listItem', 'apple')))),
      container('table', 'table', { type: 'tableRow', content: [cell({ type: 'paragraph', attrs: { id: expect.any(String) } }), cell(paragraph('right', text('right')))] }),
      image,
      paragraph('ask', { type: 'mention', attrs: { id: 'bob', label: 'Bob' } }),
      paragraph('address', text('Street')),
    ]);

    setText(document, '');
    expect(documentText(document)).toBe('');
    expect(blocks(document).map((block) => block.type)).toEqual(['bulletList', 'table', 'image', 'paragraph']);
  });

  it('keeps the look of a long page that changes at both ends', () => {
    const long = Array.from({ length: 2_100 }, (_, index) => paragraph(`p${index}`, text(`line ${index}`, { type: 'bold' })));
    const document = page();
    document.getXmlFragment('default').insert(0, long.map((node) => build(node) as Y.XmlElement));

    setText(document, documentText(document).replace('line 0', 'first').replace('line 2099', 'last'));

    expect(blocks(document)).toEqual([paragraph('p0', text('first', { type: 'bold' })), ...long.slice(1, -1), paragraph('p2099', text('last', { type: 'bold' }))]);
  });

  it('keeps what someone else types on another line at the same time', () => {
    const document = page(paragraph('a', text('Milk')), paragraph('b', text('Tea')));
    const elsewhere = new Y.Doc();
    Y.applyUpdate(elsewhere, Y.encodeStateAsUpdate(document));
    ((elsewhere.getXmlFragment('default').get(1) as Y.XmlElement).get(0) as Y.XmlText).insert(3, ' bags');

    setText(document, 'Oat milk\nTea');
    Y.applyUpdate(document, Y.encodeStateAsUpdate(elsewhere));

    expect(blocks(document)).toEqual([paragraph('a', text('Oat milk')), paragraph('b', text('Tea bags'))]);
  });
});
