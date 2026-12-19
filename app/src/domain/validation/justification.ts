export const MAX_JUSTIFICATION = 255;

export function justificationLength(text: string): number {
  return [...text.trim()].length;
}

export function validateJustification(text: string): 'required' | 'too-long' | null {
  const length = justificationLength(text);
  if (length === 0) return 'required';
  return length > MAX_JUSTIFICATION ? 'too-long' : null;
}
