import { describe, expect, it } from 'vitest';
import * as Y from 'yjs';
import { fillBlockIds } from '../src/notes/block-ids';

function page() {
  const document = new Y.Doc();
  const fragment = document.getXmlFragment('default');
  const heading = new Y.XmlElement('heading');
  const list = new Y.XmlElement('bulletList');
  const item = new Y.XmlElement('listItem');
  const named = new Y.XmlElement('paragraph');
  named.setAttribute('id', 'kept');
  item.insert(0, [new Y.XmlElement('paragraph')]);
  list.insert(0, [item]);
  fragment.insert(0, [heading, list, named]);
  return fragment;
}

const ids = (parent: Y.XmlFragment | Y.XmlElement): unknown[] => parent.toArray().flatMap((child) => (child instanceof Y.XmlElement ? [child.getAttribute('id'), ...ids(child)] : []));

describe('block ids', () => {
  it('gives every block without an id a stable one and keeps existing ids', () => {
    const first = page();
    const second = page();
    fillBlockIds(first, 'page-1');
    fillBlockIds(second, 'page-1');
    expect(ids(first)).toEqual(ids(second));
    expect(ids(first).at(-1)).toBe('kept');
    expect(new Set(ids(first)).size).toBe(5);
    for (const id of ids(first).slice(0, -1)) expect(id).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-8[0-9a-f]{3}-[0-9a-f]{12}$/);
  });

  it('makes different ids for different pages', () => {
    const first = page();
    const second = page();
    fillBlockIds(first, 'page-1');
    fillBlockIds(second, 'page-2');
    expect(ids(first)[0]).not.toBe(ids(second)[0]);
  });
});
