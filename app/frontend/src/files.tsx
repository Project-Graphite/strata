import { useEffect, useRef, useState } from 'react';
import { readBlob } from './api';
import { useAuth } from './auth';
import type { TagColor } from './ui';
import type { Item, SpaceRole } from './spaces';

export const maxUploadBytes = 25 * 1024 * 1024;
const maxPhotoSide = 2560;
const photoTypes = new Set(['image/jpeg', 'image/webp']);
const previewTypes = new Set(['image/jpeg', 'image/png', 'image/gif', 'image/webp']);

export function fileSize(bytes: number) {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${Number((bytes / 1024 / 1024).toFixed(1))} MB`;
}

export async function preparedUpload(file: File): Promise<Blob> {
  if (!photoTypes.has(file.type) || typeof createImageBitmap !== 'function') return file;
  const bitmap = await createImageBitmap(file);
  const scale = Math.min(1, maxPhotoSide / Math.max(bitmap.width, bitmap.height));
  const canvas = document.createElement('canvas');
  canvas.width = Math.round(bitmap.width * scale);
  canvas.height = Math.round(bitmap.height * scale);
  canvas.getContext('2d')!.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  bitmap.close();
  const encoded = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, file.type, 0.85));
  return encoded && encoded.size < file.size ? encoded : file;
}

export interface DriveEntry {
  id: string;
  kind: 'folder' | 'file';
  name: string;
  mimeType: string | null;
  sizeBytes: number | null;
  createdAt: string | null;
  updatedAt: string | null;
  shared?: boolean;
}

export interface DriveSpace {
  id: string;
  slug: string;
  name: string;
  color: TagColor;
  role: SpaceRole;
  fileCount?: number;
  updatedAt?: string | null;
}

export interface DriveListing {
  path: { id: string; name: string }[];
  entries: DriveEntry[];
  spaces?: DriveSpace[];
  space?: DriveSpace;
}

export const filesTabs = (active: 'files' | 'storage') => [
  { active: active === 'files', href: '/files', label: 'Files' },
  { active: active === 'storage', href: '/files/storage', label: 'Storage' },
];

export async function uploadFile(request: ReturnType<typeof useAuth>['request'], spaceId: string | null, file: File, folderId?: string | null) {
  return request<Item>(spaceId ? `/spaces/${spaceId}/files` : `/me/files${folderId ? `?folderId=${folderId}` : ''}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/octet-stream', 'X-File-Name': encodeURIComponent(file.name) },
    body: await preparedUpload(file),
  });
}

export async function uploadFiles(request: ReturnType<typeof useAuth>['request'], spaceId: string | null, files: File[], folderId?: string | null) {
  const accepted = files.filter((file) => file.size <= maxUploadBytes);
  const refused = files.filter((file) => file.size > maxUploadBytes);
  for (const file of accepted) await uploadFile(request, spaceId, file, folderId);
  return [
    accepted.length === 1 ? `Added ${accepted[0]!.name}.` : accepted.length ? `Added ${accepted.length} files.` : '',
    refused.length ? `${refused.map((file) => file.name).join(', ')} ${refused.length === 1 ? 'is' : 'are'} over 25 MB.` : '',
  ]
    .filter(Boolean)
    .join(' ');
}

export function saveBlob(blob: Blob, name: string) {
  const link = document.createElement('a');
  link.href = URL.createObjectURL(blob);
  link.download = name;
  link.click();
  URL.revokeObjectURL(link.href);
}

export const previewable = (mimeType: string) => previewTypes.has(mimeType);

export function hasPreview(item: Item) {
  return Boolean(item.file && previewable(item.file.mimeType));
}

export function FilePreview({ className = 'h-14 w-14 shrink-0 rounded-field border border-line object-cover', item }: { className?: string; item: Pick<Item, 'id'> }) {
  const { request } = useAuth();
  const [url, setUrl] = useState('');
  const [visible, setVisible] = useState(false);
  const placeholder = useRef<HTMLSpanElement>(null);

  useEffect(() => {
    if (visible) return;
    const observer = new IntersectionObserver((entries) => {
      if (entries.some((entry) => entry.isIntersecting)) setVisible(true);
    }, { rootMargin: '200px' });
    observer.observe(placeholder.current!);
    return () => observer.disconnect();
  }, [visible]);

  useEffect(() => {
    if (!visible) return;
    const controller = new AbortController();
    let created = '';
    void request<Blob>(`/files/${item.id}`, { signal: controller.signal }, readBlob)
      .then((blob) => {
        created = URL.createObjectURL(blob);
        setUrl(created);
      })
      .catch(() => setUrl(''));
    return () => {
      controller.abort();
      if (created) URL.revokeObjectURL(created);
    };
  }, [item.id, request, visible]);

  return url ? (
    <img alt="" className={className} src={url} />
  ) : (
    <span aria-hidden="true" className={`${className} bg-surface`} ref={placeholder} />
  );
}

export const fileTypeNames: Record<string, string> = {
  image: 'Images',
  pdf: 'PDFs',
  document: 'Documents',
  spreadsheet: 'Spreadsheets',
  presentation: 'Presentations',
  archive: 'Zip archives',
  text: 'Text files',
};
