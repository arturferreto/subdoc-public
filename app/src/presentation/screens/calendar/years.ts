import { todayIn } from '@/domain/time/month-grid';
import { LIMITS } from '@/domain/validation/catalog-form';

export const YEAR_RANGE = { min: LIMITS.minYear, max: LIMITS.maxYear } as const;

export function currentYear(): number {
  return Number(todayIn().slice(0, 4));
}

function clamp(year: number): number {
  return Math.min(YEAR_RANGE.max, Math.max(YEAR_RANGE.min, year));
}

export function yearParam(value: string | undefined): number {
  return clamp(/^\d{4}$/.test(value ?? '') ? Number(value) : currentYear());
}

export function nextNewYear(years: readonly number[]): number {
  return clamp(Math.max(currentYear(), ...years) + 1);
}
