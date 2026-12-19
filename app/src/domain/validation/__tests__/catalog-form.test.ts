import {
  findByNaturalKey,
  naturalKey,
  validateClassYear,
  validateRequiredText,
  validateRequiredChoice,
} from '../catalog-form';

describe('validateRequiredText', () => {
  it('requires a value after trimming', () => {
    expect(validateRequiredText('', 120)).toBe('required');
    expect(validateRequiredText('   ', 120)).toBe('required');
  });

  it('counts characters, not UTF-16 units, against the contract limit', () => {
    expect(validateRequiredText('a'.repeat(20), 20)).toBeNull();
    expect(validateRequiredText('a'.repeat(21), 20)).toBe('too-long');
    expect(validateRequiredText('é'.repeat(20), 20)).toBeNull();
    expect(validateRequiredText('😀'.repeat(20), 20)).toBeNull();
  });

  it('ignores surrounding spaces when measuring', () => {
    expect(validateRequiredText(`  ${'a'.repeat(20)}  `, 20)).toBeNull();
  });
});

describe('validateRequiredChoice', () => {
  it('requires a selected id', () => {
    expect(validateRequiredChoice(null)).toBe('required');
    expect(validateRequiredChoice('')).toBe('required');
    expect(validateRequiredChoice('course-1')).toBeNull();
  });
});

describe('validateClassYear (ClassInput.year: integer 2000..2100)', () => {
  it('requires the year', () => {
    expect(validateClassYear('')).toBe('required');
    expect(validateClassYear('  ')).toBe('required');
  });

  it('accepts four digits inside the range', () => {
    expect(validateClassYear('2000')).toBeNull();
    expect(validateClassYear('2026')).toBeNull();
    expect(validateClassYear(' 2100 ')).toBeNull();
  });

  it('refuses anything that is not a whole number', () => {
    expect(validateClassYear('20a6')).toBe('invalid');
    expect(validateClassYear('2026.5')).toBe('invalid');
    expect(validateClassYear('-2026')).toBe('invalid');
  });

  it('refuses years out of range', () => {
    expect(validateClassYear('1999')).toBe('out-of-range');
    expect(validateClassYear('2101')).toBe('out-of-range');
    expect(validateClassYear('26')).toBe('out-of-range');
  });
});

describe('naturalKey (uniqueness of acronyms and names, B1)', () => {
  it('ignores case, surrounding spaces and repeated inner spaces', () => {
    expect(naturalKey('  Banco   de Dados ')).toBe('banco de dados');
    expect(naturalKey('INF')).toBe(naturalKey(' inf '));
  });

  it('compares in NFC and treats any Unicode space as a space', () => {
    expect(naturalKey('Fi\u0301sica')).toBe(naturalKey('F\u00edsica'));
    expect(naturalKey('Banco\u00a0de\u2003Dados')).toBe('banco de dados');
  });

  it('keeps accents: only case and spaces are ignored', () => {
    expect(naturalKey('Física')).not.toBe(naturalKey('Fisica'));
  });
});

describe('findByNaturalKey', () => {
  const items = [
    { id: 'a', key: 'INF' },
    { id: 'b', key: 'ADM' },
  ];

  it('finds another record with the same key', () => {
    expect(findByNaturalKey(items, (item) => item.key, ' inf ', null)?.id).toBe('a');
  });

  it('skips the record being edited', () => {
    expect(findByNaturalKey(items, (item) => item.key, 'INF', 'a')).toBeNull();
  });

  it('returns null when nothing matches or the key is blank', () => {
    expect(findByNaturalKey(items, (item) => item.key, 'TADS', null)).toBeNull();
    expect(findByNaturalKey(items, (item) => item.key, '  ', null)).toBeNull();
  });
});
