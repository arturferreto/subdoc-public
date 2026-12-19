export function fold(text: string): string {
  return text.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().trim();
}

export function matchesQuery(query: string, ...texts: readonly string[]): boolean {
  const needle = fold(query);
  return !needle || texts.some((text) => fold(text).includes(needle));
}

export function byText<T>(textOf: (item: T) => string): (a: T, b: T) => number {
  return (a, b) => textOf(a).localeCompare(textOf(b), 'pt-BR', { sensitivity: 'base' });
}
