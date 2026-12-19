import { randomUUID } from 'expo-crypto';

export function ifMatch(version: number): string {
  return `"${version}"`;
}

export function newIdempotencyKey(): string {
  return randomUUID();
}
