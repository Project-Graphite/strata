import { createHash } from 'node:crypto';
import * as Y from 'yjs';

const blockTypes = new Set(['paragraph', 'heading', 'blockquote', 'codeBlock', 'callout', 'details', 'table', 'bulletList', 'orderedList', 'taskList', 'listItem', 'taskItem', 'image', 'boardEmbed', 'childPage', 'horizontalRule', 'columns', 'fileAttachment', 'linkCard', 'youtube', 'tableOfContents']);

export function fillBlockIds(parent: Y.XmlFragment | Y.XmlElement, seed: string) {
  parent.toArray().forEach((child, index) => {
    if (!(child instanceof Y.XmlElement)) return;
    const path = `${seed}/${index}`;
    if (blockTypes.has(child.nodeName) && !child.getAttribute('id')) {
      const hash = createHash('sha256').update(path).digest('hex');
      child.setAttribute('id', `${hash.slice(0, 8)}-${hash.slice(8, 12)}-4${hash.slice(13, 16)}-8${hash.slice(17, 20)}-${hash.slice(20, 32)}`);
    }
    fillBlockIds(child, path);
  });
}
