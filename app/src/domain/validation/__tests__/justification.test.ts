import { justificationLength, validateJustification } from '../justification';

describe('justification (§20)', () => {
  it('is required: empty or only spaces fails', () => {
    expect(validateJustification('')).toBe('required');
    expect(validateJustification('   \n ')).toBe('required');
  });

  it('accepts up to 255 characters, counted without the outer spaces', () => {
    expect(validateJustification('a'.repeat(255))).toBeNull();
    expect(validateJustification(`  ${'a'.repeat(255)}  `)).toBeNull();
    expect(validateJustification('a'.repeat(256))).toBe('too-long');
  });

  it('counts code points, so an emoji is one character like in the API', () => {
    expect(justificationLength('📚')).toBe(1);
    expect(validateJustification('📚'.repeat(255))).toBeNull();
  });
});
