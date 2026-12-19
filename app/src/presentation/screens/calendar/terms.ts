import type {
  AcademicTerm,
  AcademicTermChanges,
  AcademicTermInput,
} from '@/domain/models/academic';
import { validateTermDates, validateTermsOrder } from '@/domain/validation/calendar-form';
import { formatDayMonth } from '@/presentation/format/date-time';
import { messageForCode, t } from '@/presentation/i18n';
import type {
  CatalogFormSpec,
  FieldErrors,
} from '@/presentation/screens/catalog/useCatalogFormModel';

export type TermValues = { start: string | null; end: string | null };

export function termId(year: number, semester: 1 | 2): string {
  return `${year}_${semester}`;
}

export function parseTermId(id: string | undefined): { year: number; semester: 1 | 2 } | null {
  const match = /^(\d{4})_([12])$/.exec(id ?? '');
  return match ? { year: Number(match[1]), semester: match[2] === '1' ? 1 : 2 } : null;
}

export function activeTerm(
  terms: readonly AcademicTerm[],
  year: number,
  semester: 1 | 2,
): AcademicTerm | null {
  return terms.find((term) => term.id === termId(year, semester) && term.isActive) ?? null;
}

export function termRange(term: AcademicTerm): string {
  const full = (date: string) => `${formatDayMonth(date)}/${date.slice(0, 4)}`;
  return t.terms.range(full(term.startDate), full(term.endDate));
}

function shortDate(date: string, year: number): string {
  return date.slice(0, 4) === String(year)
    ? formatDayMonth(date)
    : `${formatDayMonth(date)}/${date.slice(0, 4)}`;
}

export function neighbourTerms(
  terms: readonly AcademicTerm[],
  year: number,
  semester: 1 | 2,
): { before: AcademicTerm | null; after: AcademicTerm | null } {
  return semester === 1
    ? { before: activeTerm(terms, year - 1, 2), after: activeTerm(terms, year, 2) }
    : { before: activeTerm(terms, year, 1), after: activeTerm(terms, year + 1, 1) };
}

export function termSpec(
  year: number,
  semester: 1 | 2,
  terms: readonly AcademicTerm[],
): CatalogFormSpec<AcademicTerm, TermValues, AcademicTermInput, AcademicTermChanges> {
  const { before, after } = neighbourTerms(terms, year, semester);
  const duplicate = messageForCode('DUPLICATE_RESOURCE');

  function orderErrors(values: TermValues): FieldErrors<TermValues> {
    const errors: FieldErrors<TermValues> = {};
    if (before && values.start && !validateTermsOrder(before.endDate, values.start)) {
      errors.start =
        before.year === year
          ? t.terms.overlapFirstEnds(shortDate(before.endDate, year))
          : t.terms.afterPrevious(before.semester, before.year, shortDate(before.endDate, year));
    }
    if (after && values.end && !validateTermsOrder(values.end, after.startDate)) {
      errors.end =
        after.year === year
          ? t.terms.overlapSecondStarts(shortDate(after.startDate, year))
          : t.terms.beforeNext(after.semester, after.year, shortDate(after.startDate, year));
    }
    return errors;
  }

  return {
    empty: { start: null, end: null },
    valuesOf: (term) => ({ start: term.startDate, end: term.endDate }),
    validate(values) {
      const dates = validateTermDates(values.start, values.end, year);
      const errors: FieldErrors<TermValues> = {};
      if (dates.start) {
        errors.start =
          dates.start === 'out-of-year'
            ? t.terms.errors.startOutOfYear(year)
            : t.catalog.errors.required;
      }
      if (dates.end) {
        errors.end =
          dates.end === 'out-of-year'
            ? t.terms.errors.endOutOfYear(year)
            : dates.end === 'end-before-start'
              ? t.terms.errors.endBeforeStart
              : t.catalog.errors.required;
      }
      return { ...orderErrors(values), ...errors };
    },
    toInput: (values) => ({
      year,
      semester,
      startDate: values.start ?? '',
      endDate: values.end ?? '',
    }),
    toChanges: (changed, isActive) => ({
      ...(changed.start ? { startDate: changed.start } : {}),
      ...(changed.end ? { endDate: changed.end } : {}),
      ...(isActive !== undefined ? { isActive } : {}),
    }),
    fieldError(apiField, code) {
      const generic = code === 'REQUIRED' ? t.catalog.errors.required : t.catalog.errors.invalid;
      if (apiField === 'start_date') {
        return {
          field: 'start',
          message: code === 'TERM_DATES_INVALID' ? t.terms.errors.startOutOfYear(year) : generic,
        };
      }
      if (apiField === 'end_date') {
        return {
          field: 'end',
          message: code === 'TERM_DATES_INVALID' ? t.terms.errors.endInvalid(year) : generic,
        };
      }
      return null;
    },
    problemField: (code) =>
      code === 'ACADEMIC_TERM_CONFLICT'
        ? { field: semester === 2 ? 'start' : 'end', message: t.terms.conflict }
        : null,
    nameOf: () => t.terms.semester(semester),
    duplicateOf: () => null,
    duplicateField: 'start',
    texts: {
      duplicateField: duplicate,
      duplicate,
      duplicateOf: () => duplicate,
      duplicateOfInactive: () => duplicate,
      toastCreated: () => t.terms.toastSaved,
      toastDeactivated: () => t.terms.toastSaved,
      toastReactivated: () => t.terms.toastSaved,
      deactivateTitle: () => '',
      deactivateText: '',
      deactivateImpact: () => '',
      flaggedTitle: '',
    },
  };
}
