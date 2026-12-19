import {
  clearPersistence,
  collection,
  connectFirestoreEmulator,
  doc,
  getDoc,
  getDocsFromServer,
  getFirestore,
  limit,
  onSnapshot,
  orderBy,
  query,
  serverTimestamp,
  terminate,
  updateDoc,
  where,
  type FirestoreError,
  type Query,
} from '@react-native-firebase/firestore';

export function connectFirestoreToEmulator(host: string, port = 8085): void {
  connectFirestoreEmulator(getFirestore(), host, port);
}

export async function updateDocument(
  path: string,
  fields: Record<string, unknown>,
  stampNow: readonly string[] = [],
): Promise<void> {
  await updateDoc(doc(getFirestore(), path), {
    ...fields,
    ...Object.fromEntries(stampNow.map((field) => [field, serverTimestamp()])),
  });
}

export type DocumentFields = Record<string, unknown>;

export interface DocumentListener {
  onData: (fields: DocumentFields | null) => void;
  onError: (code: string) => void;
}

function errorCode(error: FirestoreError): string {
  const code = (error as { code?: unknown }).code;
  return typeof code === 'string' ? code : 'unknown';
}

export function subscribeToDocument(path: string, listener: DocumentListener): () => void {
  return onSnapshot(
    doc(getFirestore(), path),
    (snapshot) => listener.onData(snapshot.exists() ? (snapshot.data() ?? null) : null),
    (error: FirestoreError) => listener.onError(errorCode(error)),
  );
}

export async function getDocumentOnce(path: string): Promise<DocumentFields | null> {
  const snapshot = await getDoc(doc(getFirestore(), path));
  return snapshot.exists() ? (snapshot.data() ?? null) : null;
}

export interface CollectionDocument {
  id: string;
  fields: DocumentFields;
}

export interface CollectionListener {
  onData: (documents: CollectionDocument[], fromCache: boolean) => void;
  onError: (code: string) => void;
}

function listen(
  source: Query,
  listener: CollectionListener,
  includeMetadataChanges = false,
): () => void {
  return onSnapshot(
    source,
    { includeMetadataChanges },
    (snapshot) =>
      listener.onData(
        snapshot.docs.map((document) => ({ id: document.id, fields: document.data() })),
        snapshot.metadata.fromCache,
      ),
    (error: FirestoreError) => listener.onError(errorCode(error)),
  );
}

export function subscribeToCollection(path: string, listener: CollectionListener): () => void {
  return listen(collection(getFirestore(), path), listener);
}

export interface QueryFilter {
  field: string;
  op: '==' | 'array-contains' | 'in';
  value: unknown;
}

export interface QueryOptions {
  orderByDesc?: string;
  limit?: number;
  metadataChanges?: boolean;
}

export function subscribeToQuery(
  path: string,
  filters: readonly QueryFilter[],
  listener: CollectionListener,
  options: QueryOptions = {},
): () => void {
  const filtered = query(
    collection(getFirestore(), path),
    ...filters.map((filter) => where(filter.field, filter.op, filter.value)),
    ...(options.orderByDesc ? [orderBy(options.orderByDesc, 'desc')] : []),
    ...(options.limit ? [limit(options.limit)] : []),
  );
  return listen(filtered, listener, options.metadataChanges ?? false);
}

export async function getLatestFromServer(
  path: string,
  filters: readonly QueryFilter[],
  field: string,
): Promise<CollectionDocument | null> {
  const snapshot = await getDocsFromServer(
    query(
      collection(getFirestore(), path),
      ...filters.map((filter) => where(filter.field, filter.op, filter.value)),
      orderBy(field, 'desc'),
      limit(1),
    ),
  );
  const latest = snapshot.docs[0];
  return latest ? { id: latest.id, fields: latest.data() } : null;
}

export async function clearFirestoreData(): Promise<void> {
  const firestore = getFirestore();
  await terminate(firestore);
  await clearPersistence(firestore);
}
