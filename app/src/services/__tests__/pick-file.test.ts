import { getDocumentAsync } from 'expo-document-picker';
import { Directory, File } from 'expo-file-system';
import { convertFormDataAsync } from 'expo/src/winter/fetch/convertFormData';

import { clearPickedFiles, discardPickedFile, pickCsvFile, pickedFilePart } from '../pick-file';

const mockFile = { delete: jest.fn(), bytes: jest.fn() };
const mockFolder = { exists: true, delete: jest.fn() };
jest.mock('expo-file-system', () => ({
  Paths: { cache: 'cache-dir' },
  Directory: jest.fn(() => mockFolder),
  File: jest.fn(() => mockFile),
}));
jest.mock('expo-document-picker', () => ({ getDocumentAsync: jest.fn() }));

const picked = jest.mocked(getDocumentAsync);

beforeEach(() => jest.clearAllMocks());

describe('pickCsvFile', () => {
  it('gives the picked spreadsheet, without a size the picker did not know', async () => {
    picked.mockResolvedValueOnce({
      canceled: false,
      assets: [{ uri: 'file:///cache/DocumentPicker/a.csv', name: 'a.csv', mimeType: 'text/csv' }],
    } as never);

    await expect(pickCsvFile()).resolves.toEqual({
      uri: 'file:///cache/DocumentPicker/a.csv',
      name: 'a.csv',
      size: null,
      mimeType: 'text/csv',
    });
    expect(picked).toHaveBeenCalledWith(expect.objectContaining({ copyToCacheDirectory: true }));
  });

  it('gives null when the picker is closed', async () => {
    picked.mockResolvedValueOnce({ canceled: true, assets: null } as never);

    await expect(pickCsvFile()).resolves.toBeNull();
  });
});

describe('pickedFilePart', () => {
  const copy = 'file:///data/user/0/app/cache/DocumentPicker/0c9f2e7a.csv';

  function encode(part: unknown) {
    return convertFormDataAsync({ entries: () => [['file', part]] } as unknown as FormData, 'B');
  }

  it('sends the bytes of the picked copy under the original name, as the app fetch encodes them', async () => {
    const header = '\uFEFFdia;inicio;fim;curso;turma;disciplina;professor;de;ate\r\n';
    const line =
      'SEGUNDA;07:30;08:20;Técnico em Informática para Internet;1º Ano A;Matemática Aplicada;' +
      'Fulano de Tal da Silva;2026-03-01;2026-12-15\r\n';
    const text = header + line.repeat(448);
    const bytes = new TextEncoder().encode(text);
    mockFile.bytes.mockResolvedValueOnce(bytes);

    const { body } = await encode(
      pickedFilePart({ uri: copy, name: 'modelo_grade.csv', size: bytes.length, mimeType: null }),
    );

    expect(File).toHaveBeenCalledWith(copy);
    expect(bytes.length).toBeGreaterThan(60_000);
    const head =
      '--B\r\ncontent-disposition: form-data; name="file"; filename="modelo_grade.csv"\r\n' +
      'content-type: text/csv\r\n\r\n';
    expect(new TextDecoder().decode(body)).toBe(`${head}${text}\r\n--B--\r\n`);
    const start = new TextEncoder().encode(head).length;
    expect(Array.from(body.slice(start, start + 3))).toEqual([0xef, 0xbb, 0xbf]);
  });

  it('replaces the React Native { uri } part, which the app fetch refuses to encode', async () => {
    await expect(encode({ uri: copy, name: 'a.csv', type: 'text/csv' })).rejects.toThrow(
      'Unsupported FormDataPart implementation',
    );
  });
});

describe('the picked copies', () => {
  it('deletes one copy, and the whole picker folder at sign-out, never throwing', () => {
    discardPickedFile({
      uri: 'file:///cache/DocumentPicker/a.csv',
      name: 'a.csv',
      size: 1,
      mimeType: null,
    });
    expect(File).toHaveBeenCalledWith('file:///cache/DocumentPicker/a.csv');
    expect(mockFile.delete).toHaveBeenCalled();

    clearPickedFiles();
    expect(Directory).toHaveBeenCalledWith('cache-dir', 'DocumentPicker');
    expect(mockFolder.delete).toHaveBeenCalled();

    mockFile.delete.mockImplementationOnce(() => {
      throw new Error('gone');
    });
    expect(() =>
      discardPickedFile({ uri: 'file:///gone.csv', name: 'gone.csv', size: 1, mimeType: null }),
    ).not.toThrow();
  });
});
