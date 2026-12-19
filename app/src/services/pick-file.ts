import { getDocumentAsync } from 'expo-document-picker';
import { Directory, File, Paths } from 'expo-file-system';

import type { PickedFile } from '@/domain/models/import';

export async function pickCsvFile(): Promise<PickedFile | null> {
  const result = await getDocumentAsync({
    type: ['text/csv', 'text/comma-separated-values', 'text/plain', 'application/vnd.ms-excel'],
    copyToCacheDirectory: true,
    multiple: false,
  });
  const asset = result.canceled ? null : result.assets[0];
  return asset
    ? {
        uri: asset.uri,
        name: asset.name,
        size: asset.size ?? null,
        mimeType: asset.mimeType ?? null,
      }
    : null;
}

export function pickedFilePart(file: PickedFile): Blob {
  return {
    name: file.name,
    type: file.mimeType ?? 'text/csv',
    bytes: () => new File(file.uri).bytes(),
  } as unknown as Blob;
}

export function discardPickedFile(file: PickedFile): void {
  try {
    new File(file.uri).delete();
  } catch {}
}

export function clearPickedFiles(): void {
  try {
    const folder = new Directory(Paths.cache, 'DocumentPicker');
    if (folder.exists) folder.delete();
  } catch {}
}
