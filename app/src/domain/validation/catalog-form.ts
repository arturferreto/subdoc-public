export type TextFieldError = 'required' | 'too-long';
export type ChoiceError = 'required';
export type YearError = 'required' | 'invalid' | 'out-of-range';

export const LIMITS = {
  courseName: 120,
  courseAcronym: 20,
  className: 60,
  subjectName: 120,
  timeSlotName: 60,
  minYear: 2000,
  maxYear: 2100,
} as const;

export function validateRequiredText(value: string, maxLength: number): TextFieldError | null {
  const trimmed = value.trim();
  if (!trimmed) {
    return 'required';
  }
  return [...trimmed].length > maxLength ? 'too-long' : null;
}

export function validateRequiredChoice(id: string | null): ChoiceError | null {
  return id ? null : 'required';
}

export function validateClassYear(value: string): YearError | null {
  const trimmed = value.trim();
  if (!trimmed) {
    return 'required';
  }
  if (!/^\d+$/.test(trimmed)) {
    return 'invalid';
  }
  const year = Number(trimmed);
  return year < LIMITS.minYear || year > LIMITS.maxYear ? 'out-of-range' : null;
}

export function naturalKey(text: string): string {
  return text.normalize('NFC').trim().replace(/\s+/gu, ' ').toLocaleLowerCase('pt-BR');
}

export function findByNaturalKey<T extends { id: string }>(
  items: readonly T[],
  keyOf: (item: T) => string,
  key: string,
  exceptId: string | null,
): T | null {
  const needle = naturalKey(key);
  if (!needle) {
    return null;
  }
  return items.find((item) => item.id !== exceptId && naturalKey(keyOf(item)) === needle) ?? null;
}
