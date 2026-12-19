import { subscribeToCollection } from '@/firebase';

export interface LiveListListener<T> {
  onData: (items: T[], fromCache: boolean) => void;
  onError: (code: string) => void;
}

export function watchCollection<T>(
  path: string,
  map: (id: string, fields: unknown) => T | null,
  listener: LiveListListener<T>,
): () => void {
  return subscribeToCollection(path, {
    onData(documents, fromCache) {
      const items = documents
        .map((document) => map(document.id, document.fields))
        .filter((item): item is T => item !== null);
      listener.onData(items, fromCache);
    },
    onError: listener.onError,
  });
}
