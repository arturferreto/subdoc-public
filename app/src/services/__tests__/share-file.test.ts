import { Directory } from 'expo-file-system';
import { shareAsync } from 'expo-sharing';

import { clearSharedFiles, safeFileName, shareTextFile } from '../share-file';

const mockFile = {
  create: jest.fn(),
  write: jest.fn(),
  delete: jest.fn(),
  uri: 'file:///cache/shared/report.csv',
};
const mockFolder = {
  exists: false,
  create: jest.fn(() => {
    mockFolder.exists = true;
  }),
  delete: jest.fn(() => {
    mockFolder.exists = false;
  }),
};
const mockFileArgs: unknown[][] = [];
jest.mock('expo-file-system', () => ({
  Paths: { cache: 'cache-dir' },
  Directory: jest.fn(() => mockFolder),
  File: jest.fn((...args: unknown[]) => {
    mockFileArgs.push(args);
    return mockFile;
  }),
}));
jest.mock('expo-sharing', () => ({ shareAsync: jest.fn(async () => undefined) }));

const BACKSLASH = String.fromCharCode(92);

beforeEach(() => {
  jest.clearAllMocks();
  mockFileArgs.length = 0;
  mockFolder.exists = false;
});

describe('shareTextFile (ADM-11, M-02)', () => {
  it('writes the file in its folder and shares it with its type', async () => {
    await shareTextFile('report.csv', 'a;b', 'text/csv', 'Compartilhar');

    expect(mockFolder.create).toHaveBeenCalledWith({ intermediates: true });
    expect(mockFileArgs[0]).toEqual([mockFolder, 'report.csv']);
    expect(mockFile.write).toHaveBeenCalledWith('a;b');
    expect(shareAsync).toHaveBeenCalledWith('file:///cache/shared/report.csv', {
      mimeType: 'text/csv',
      dialogTitle: 'Compartilhar',
      UTI: 'public.comma-separated-values-text',
    });
  });

  it('leaves the file for the target app, which may read it after the sheet answers (I-2)', async () => {
    await shareTextFile('report.csv', 'a;b', 'text/csv', 'Compartilhar');

    expect(mockFile.delete).not.toHaveBeenCalled();
    expect(mockFolder.delete).not.toHaveBeenCalled();
  });

  it('removes the file of the last share before writing the next one', async () => {
    mockFolder.exists = true;

    await shareTextFile('report.csv', 'a;b', 'text/csv', 'Compartilhar');

    const removed = mockFolder.delete.mock.invocationCallOrder[0]!;
    const written = mockFile.write.mock.invocationCallOrder[0]!;
    expect(removed).toBeLessThan(written);
  });

  it('keeps only a base name from a header', () => {
    expect(safeFileName('../../etc/report.csv')).toBe('report.csv');
    expect(safeFileName(`dir${BACKSLASH}report.csv`)).toBe('report.csv');
    expect(safeFileName(`re${String.fromCharCode(0)}port${String.fromCharCode(10)}.csv`)).toBe(
      'report.csv',
    );
    expect(safeFileName('report..csv')).toBe('report.csv');
    expect(safeFileName('..')).toBe('arquivo');
    expect(safeFileName('')).toBe('arquivo');
  });

  it('empties the folder of the shared files, and never throws', () => {
    clearSharedFiles();
    expect(mockFolder.delete).not.toHaveBeenCalled();

    mockFolder.exists = true;
    clearSharedFiles();
    expect(mockFolder.delete).toHaveBeenCalled();

    jest.mocked(Directory).mockImplementationOnce(() => {
      throw new Error('no cache');
    });
    expect(() => clearSharedFiles()).not.toThrow();
  });
});
