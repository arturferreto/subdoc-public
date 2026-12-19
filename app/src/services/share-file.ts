import { Directory, File, Paths } from 'expo-file-system';
import { shareAsync } from 'expo-sharing';

const SHARED_FOLDER = 'shared';
const BACKSLASH = String.fromCharCode(92);

export function safeFileName(name: string): string {
  const base =
    name
      .split('/')
      .flatMap((part) => part.split(BACKSLASH))
      .pop() ?? '';
  const printable = [...base]
    .filter((char) => char.charCodeAt(0) >= 32 && char.charCodeAt(0) !== 127)
    .join('');
  const clean = printable.replace(/\.{2,}/g, '.').trim();
  return clean === '' || clean === '.' ? 'arquivo' : clean;
}

export async function shareTextFile(
  name: string,
  content: string,
  mimeType: string,
  dialogTitle: string,
): Promise<void> {
  clearSharedFiles();
  const folder = new Directory(Paths.cache, SHARED_FOLDER);
  if (!folder.exists) folder.create({ intermediates: true });
  const file = new File(folder, safeFileName(name));
  file.create({ overwrite: true });
  file.write(content);
  await shareAsync(file.uri, { mimeType, dialogTitle, UTI: 'public.comma-separated-values-text' });
}

export function clearSharedFiles(): void {
  try {
    const folder = new Directory(Paths.cache, SHARED_FOLDER);
    if (folder.exists) folder.delete();
  } catch {}
}
