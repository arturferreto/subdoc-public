import { fireEvent, render, screen } from '@testing-library/react-native';
import type { ComponentProps } from 'react';

import type { UserRepository } from '@/data/repositories/user-repository';
import { NO_FILTERS } from '@/domain/policies/substitution-filters';
import { statusLabel, substitutionTypeLabel, t } from '@/presentation/i18n';
import { RepositoriesProvider } from '@/presentation/session/RepositoriesContext';
import {
  emptyAcademicRepositories,
  fakeCatalogRepository,
  makeClass,
  makeCourse,
  makeOffering,
  makeTeacher,
} from '@/test-utils/catalog';

import { filterChips } from '../filter-chips';
import { FiltersSheet } from '../FiltersSheet';

const texts = t.filters;

async function open(props: Partial<ComponentProps<typeof FiltersSheet>> = {}) {
  const onApply = jest.fn();
  const repositories = {
    users: {} as UserRepository,
    ...emptyAcademicRepositories(),
    teacherDirectory: fakeCatalogRepository([
      {
        ...makeTeacher({ id: 'u-bia', name: 'Bia Teste', email: 'bia@school.example' }),
        version: 1,
      },
      {
        ...makeTeacher({
          id: 'u-cris',
          name: 'Cris Teste',
          email: 'cris@school.example',
          isActive: false,
        }),
        version: 1,
      },
    ]).repository,
    courses: fakeCatalogRepository([
      makeCourse(),
      makeCourse({ id: 'c-beta', name: 'Curso Técnico Beta' }),
    ]).repository,
    classes: fakeCatalogRepository([
      makeClass(),
      makeClass({ id: 'k-2b', courseId: 'c-beta', name: '2º Ano Beta' }),
    ]).repository,
    academicTerms: fakeCatalogRepository([
      {
        id: '2026-2',
        isActive: true,
        version: 1,
        year: 2026,
        semester: 2 as const,
        startDate: '2026-07-27',
        endDate: '2026-12-18',
      },
    ]).repository,
    offerings: fakeCatalogRepository([
      makeOffering(),
      makeOffering({ id: 'k-1a__s-fis', subjectId: 's-fis', subjectName: 'Física I' }),
    ]).repository,
  };
  await render(
    <RepositoriesProvider repositories={repositories}>
      <FiltersSheet
        value={NO_FILTERS}
        scope="week"
        today="2026-10-13"
        isAdmin={false}
        onApply={onApply}
        onClose={jest.fn()}
        {...props}
      />
    </RepositoriesProvider>,
  );
  return { onApply };
}

describe('FiltersSheet (HIS-02)', () => {
  it('chains course, class and subject, and applies with the names for the chips', async () => {
    const { onApply } = await open();
    expect(screen.getByTestId('filter-class')).toBeDisabled();
    expect(screen.getAllByText(texts.pickCourseFirst)).toHaveLength(2);

    await fireEvent.press(screen.getByTestId('filter-course'));
    await fireEvent.press(screen.getByText('Curso Técnico Alfa'));
    await fireEvent.press(screen.getByTestId('filter-class'));
    expect(screen.queryByText('2º Ano Beta')).toBeNull();
    await fireEvent.press(screen.getByText('1º Ano Alfa'));
    await fireEvent.press(screen.getByTestId('filter-subject'));
    await fireEvent.press(screen.getByText('Física I'));
    await fireEvent.press(screen.getByText(statusLabel.CONFIRMED));
    await fireEvent.press(screen.getByText(substitutionTypeLabel.CLASS_SWAP));
    await fireEvent.press(screen.getByTestId('filters-apply'));

    expect(onApply).toHaveBeenCalledWith(
      {
        ...NO_FILTERS,
        courseId: 'c-inf',
        classId: 'k-1a',
        subjectId: 's-fis',
        statuses: ['CONFIRMED'],
        type: 'CLASS_SWAP',
      },
      {
        teacher: undefined,
        course: 'Curso Técnico Alfa',
        class: '1º Ano Alfa',
        subject: 'Física I',
      },
    );
  });

  it('lists every teacher with the e-mail below, the inactive ones marked (§49)', async () => {
    const { onApply } = await open();
    await fireEvent.press(screen.getByTestId('filter-teacher'));
    expect(screen.getByText('bia@school.example')).toBeOnTheScreen();
    await fireEvent.press(screen.getByText('Cris Teste (cadastro inativo)'));
    await fireEvent.press(screen.getByTestId('filters-apply'));

    expect(onApply).toHaveBeenCalledWith(
      { ...NO_FILTERS, teacherId: 'u-cris' },
      expect.objectContaining({ teacher: 'Cris Teste (cadastro inativo)' }),
    );
  });

  it('leaves "Cancelada" out of the week and says why; the history keeps it (§48)', async () => {
    await open();
    expect(screen.queryByText(statusLabel.CANCELLED)).toBeNull();
    expect(screen.getByText(texts.cancelledOut)).toBeOnTheScreen();
    expect(screen.getByText(texts.weekTitle)).toBeOnTheScreen();

    await open({ scope: 'history' });
    expect(screen.getByText(statusLabel.CANCELLED)).toBeOnTheScreen();
  });

  it('offers "Pendentes com data passada" only to an ADMIN (R-05, M6-1)', async () => {
    await open();
    expect(screen.queryByText(texts.overdueOnly)).toBeNull();
    expect(screen.getByText(texts.reviewOnly)).toBeOnTheScreen();

    const { onApply } = await open({ isAdmin: true });
    await fireEvent(screen.getByTestId('filter-overdue'), 'valueChange', true);
    await fireEvent.press(screen.getByTestId('filters-apply'));
    expect(onApply).toHaveBeenCalledWith({ ...NO_FILTERS, overdueOnly: true }, expect.anything());
  });

  it('clears the whole draft with "Limpar"', async () => {
    const { onApply } = await open({
      value: { ...NO_FILTERS, statuses: ['CONFIRMED'], reviewOnly: true },
    });
    await fireEvent.press(screen.getByTestId('filters-clear'));
    await fireEvent.press(screen.getByTestId('filters-apply'));
    expect(onApply).toHaveBeenCalledWith(NO_FILTERS, expect.anything());
  });
});

describe('FiltersSheet on the history', () => {
  const last30 = { ...NO_FILTERS, dateFrom: '2026-09-13', dateTo: '2026-10-13' };

  it('picks a range shortcut, the semester from the active term (M-09)', async () => {
    const { onApply } = await open({ scope: 'history', value: last30, defaults: last30 });
    expect(screen.getByRole('radio', { name: texts.last30 })).toBeChecked();

    await fireEvent.press(screen.getByText(texts.thisSemester));
    await fireEvent.press(screen.getByTestId('filters-apply'));
    expect(onApply).toHaveBeenCalledWith(
      { ...NO_FILTERS, dateFrom: '2026-07-27', dateTo: '2026-12-18' },
      expect.anything(),
    );
  });

  it('takes a custom range, and blocks an end before the start', async () => {
    const { onApply } = await open({ scope: 'history', value: last30, defaults: last30 });
    await fireEvent.press(screen.getByText(texts.custom));
    expect(screen.getByTestId('filter-from')).toHaveAccessibleName(`${texts.from}: 13/09/2026`);

    await fireEvent.press(screen.getByTestId('filter-to'));
    await fireEvent.press(screen.getByLabelText(t.calendarSheet.previousMonth));
    await fireEvent.press(screen.getByTestId('day-2026-09-01'));
    await fireEvent.press(screen.getByText(t.calendarSheet.confirm));
    expect(screen.getByText(texts.rangeError)).toBeOnTheScreen();
    expect(screen.getByTestId('filters-apply')).toBeDisabled();

    await fireEvent.press(screen.getByTestId('filter-to'));
    await fireEvent.press(screen.getByTestId('day-2026-09-20'));
    await fireEvent.press(screen.getByText(t.calendarSheet.confirm));
    await fireEvent.press(screen.getByTestId('filters-apply'));
    expect(onApply).toHaveBeenCalledWith(
      { ...NO_FILTERS, dateFrom: '2026-09-13', dateTo: '2026-09-20' },
      expect.anything(),
    );
  });

  it('goes back to the last 30 days with "Limpar"', async () => {
    const { onApply } = await open({
      scope: 'history',
      value: { ...NO_FILTERS, statuses: ['CANCELLED'] },
      defaults: last30,
    });
    await fireEvent.press(screen.getByTestId('filters-clear'));
    await fireEvent.press(screen.getByTestId('filters-apply'));
    expect(onApply).toHaveBeenCalledWith(last30, expect.anything());
  });
});

describe('filterChips', () => {
  it('turns the applied filters into removable chips, leaving "Minhas" to its own chip', () => {
    const chips = filterChips(
      {
        ...NO_FILTERS,
        teacherId: 'u-me',
        courseId: 'c-inf',
        classId: 'k-1a',
        statuses: ['CONFIRMED'],
        reviewOnly: true,
      },
      { course: 'Curso Técnico Alfa', class: '1º Ano Alfa' },
      'u-me',
    );
    expect(chips.map((chip) => chip.label)).toEqual([
      'Curso Técnico Alfa',
      '1º Ano Alfa',
      statusLabel.CONFIRMED,
      t.review.badge,
    ]);
    expect(chips[0]!.remove).toEqual({ courseId: null, classId: null, subjectId: null });
  });
});
