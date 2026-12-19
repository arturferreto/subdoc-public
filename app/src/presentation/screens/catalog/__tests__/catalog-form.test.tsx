import { act, fireEvent, render, screen, waitFor } from '@testing-library/react-native';

import { ApiError, NetworkError } from '@/domain/errors';
import type { Course, SchoolClass, Subject } from '@/domain/models/academic';
import { t } from '@/presentation/i18n';
import { fakeCatalogRepository, makeClass, makeCourse, makeSubject } from '@/test-utils/catalog';

import { CatalogFormScreen } from '../CatalogFormScreen';
import { ClassFields, CourseFields, SubjectFields } from '../fields';
import { classSpec, courseSpec, subjectSpec } from '../specs';
import { useCatalogFormModel } from '../useCatalogFormModel';

jest.mock('@/firebase', () => ({}));

const alfa = makeCourse({ id: 'c-alfa', name: 'Curso Alfa', acronym: 'ALFA', version: 3 });

interface CourseHarnessProps {
  mode?: 'create' | 'edit';
  item?: Course | null;
  items?: Course[];
  repository?: ReturnType<typeof fakeCatalogRepository<Course>>['repository'];
  offline?: boolean;
  onDone?: jest.Mock;
  onOpenExisting?: jest.Mock;
  onViewFlagged?: jest.Mock;
}

function CourseHarness({
  mode = 'edit',
  item = alfa,
  items = [alfa],
  repository = fakeCatalogRepository<Course>().repository,
  offline = false,
  onDone = jest.fn(),
  onOpenExisting = jest.fn(),
  onViewFlagged = jest.fn(),
}: CourseHarnessProps) {
  const model = useCatalogFormModel({
    mode,
    item: mode === 'edit' ? item : null,
    items,
    spec: courseSpec,
    repository,
    onDone,
    onOpenExisting,
  });
  return (
    <CatalogFormScreen
      mode={mode}
      model={model}
      name={model.base?.name ?? ''}
      texts={t.courses}
      offline={offline}
      onViewFlagged={onViewFlagged}
    >
      <CourseFields model={model} />
    </CatalogFormScreen>
  );
}

function problem(
  status: number,
  code: string,
  fieldErrors: { field: string; code: string }[] = [],
) {
  return new ApiError(status, code, null, fieldErrors);
}

describe('course form (ADM-04)', () => {
  it('creates a course and returns to the list with the new id', async () => {
    const { repository } = fakeCatalogRepository<Course>();
    repository.create.mockResolvedValue({ id: 'c-new' });
    const onDone = jest.fn();
    await render(<CourseHarness mode="create" repository={repository} onDone={onDone} />);

    expect(screen.queryByTestId('catalog-active')).toBeNull();
    expect(screen.queryByText(t.courses.deactivate)).toBeNull();
    await fireEvent.changeText(screen.getByTestId('course-name'), ' Curso Beta ');
    await fireEvent.changeText(screen.getByTestId('course-acronym'), 'BETA');
    await fireEvent.press(screen.getByTestId('catalog-save'));

    await waitFor(() =>
      expect(onDone).toHaveBeenCalledWith('Curso Curso Beta cadastrado.', 'c-new'),
    );
    expect(repository.create).toHaveBeenCalledWith({ name: ' Curso Beta ', acronym: 'BETA' });
  });

  it('checks the required fields and the acronym limit before sending', async () => {
    const { repository } = fakeCatalogRepository<Course>();
    await render(<CourseHarness mode="create" repository={repository} />);

    await fireEvent.changeText(screen.getByTestId('course-acronym'), 'A'.repeat(21));
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(screen.getByText(t.catalog.errors.required)).toBeOnTheScreen();
    expect(screen.getByText('Use até 20 caracteres.')).toBeOnTheScreen();
    expect(repository.create).not.toHaveBeenCalled();
  });

  it('on a duplicate acronym marks the field and names the existing course', async () => {
    const { repository } = fakeCatalogRepository<Course>();
    repository.create.mockRejectedValue(problem(409, 'DUPLICATE_RESOURCE'));
    const onOpenExisting = jest.fn();
    await render(
      <CourseHarness mode="create" repository={repository} onOpenExisting={onOpenExisting} />,
    );

    await fireEvent.changeText(screen.getByTestId('course-name'), 'Curso Novo');
    await fireEvent.changeText(screen.getByTestId('course-acronym'), ' alfa ');
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(
      await screen.findByText(
        'Curso Alfa já usa essa sigla. Use outra sigla ou edite o curso existente.',
      ),
    ).toBeOnTheScreen();
    expect(screen.getByText(t.courses.duplicateField)).toBeOnTheScreen();
    expect(screen.getByDisplayValue(' alfa ')).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.catalog.openExisting));
    expect(onOpenExisting).toHaveBeenCalledWith('c-alfa');
  });

  it('points to reactivation when the duplicate is inactive', async () => {
    const inactive = makeCourse({
      id: 'c-old',
      name: 'Curso Antigo',
      acronym: 'OLD',
      isActive: false,
    });
    const { repository } = fakeCatalogRepository<Course>();
    repository.create.mockRejectedValue(problem(409, 'DUPLICATE_RESOURCE'));
    await render(<CourseHarness mode="create" items={[inactive]} repository={repository} />);

    await fireEvent.changeText(screen.getByTestId('course-name'), 'Curso Novo');
    await fireEvent.changeText(screen.getByTestId('course-acronym'), 'OLD');
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(
      await screen.findByText(t.courses.duplicateOfInactive('Curso Antigo')),
    ).toBeOnTheScreen();
  });

  it('falls back to the generic duplicate text when the list does not have the record', async () => {
    const { repository } = fakeCatalogRepository<Course>();
    repository.create.mockRejectedValue(problem(409, 'DUPLICATE_RESOURCE'));
    await render(<CourseHarness mode="create" items={[]} repository={repository} />);

    await fireEvent.changeText(screen.getByTestId('course-name'), 'Curso Novo');
    await fireEvent.changeText(screen.getByTestId('course-acronym'), 'NEW');
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(await screen.findByText(t.courses.duplicate)).toBeOnTheScreen();
    expect(screen.queryByText(t.catalog.openExisting)).toBeNull();
  });

  it('maps a 400 VALIDATION_ERROR to the field', async () => {
    const { repository } = fakeCatalogRepository<Course>();
    repository.update.mockRejectedValue(
      problem(400, 'VALIDATION_ERROR', [{ field: 'acronym', code: 'MAX_LENGTH' }]),
    );
    await render(<CourseHarness repository={repository} />);

    await fireEvent.changeText(screen.getByTestId('course-acronym'), 'ALFA2');
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(await screen.findByText('Use até 20 caracteres.')).toBeOnTheScreen();
  });

  it('saves only the changed fields with the version and highlights the course', async () => {
    const { repository } = fakeCatalogRepository<Course>();
    const onDone = jest.fn();
    await render(<CourseHarness repository={repository} onDone={onDone} />);

    await fireEvent.changeText(screen.getByTestId('course-name'), 'Curso Alfa Integrado');
    await fireEvent.press(screen.getByTestId('catalog-save'));

    await waitFor(() => expect(onDone).toHaveBeenCalledWith('Salvo.', 'c-alfa'));
    expect(repository.update).toHaveBeenCalledWith('c-alfa', 3, {
      name: 'Curso Alfa Integrado',
      isActive: undefined,
    });
  });

  it('leaves without a request when nothing changed', async () => {
    const { repository } = fakeCatalogRepository<Course>();
    const onDone = jest.fn();
    await render(<CourseHarness repository={repository} onDone={onDone} />);

    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(onDone).toHaveBeenCalledWith(null, null);
    expect(repository.update).not.toHaveBeenCalled();
  });

  it('on a 412 shows the banner and reloads the untouched fields only', async () => {
    const { repository } = fakeCatalogRepository<Course>();
    repository.update.mockRejectedValue(problem(412, 'VERSION_MISMATCH'));
    const { rerender } = await render(<CourseHarness repository={repository} />);

    await fireEvent.changeText(screen.getByTestId('course-name'), 'Nome digitado');
    await fireEvent.press(screen.getByTestId('catalog-save'));
    expect(await screen.findByText(t.catalog.versionMismatch)).toBeOnTheScreen();

    const newer = { ...alfa, name: 'Nome de outra pessoa', acronym: 'ALF', version: 4 };
    await rerender(<CourseHarness item={newer} items={[newer]} repository={repository} />);

    expect(screen.getByDisplayValue('Nome digitado')).toBeOnTheScreen();
    expect(screen.getByDisplayValue('ALF')).toBeOnTheScreen();
    repository.update.mockResolvedValue({ id: 'c-alfa' });
    await fireEvent.press(screen.getByTestId('catalog-save'));
    await waitFor(() =>
      expect(repository.update).toHaveBeenLastCalledWith('c-alfa', 4, {
        name: 'Nome digitado',
        isActive: undefined,
      }),
    );
  });

  it('shows a network error in the banner', async () => {
    const { repository } = fakeCatalogRepository<Course>();
    repository.update.mockRejectedValue(new NetworkError());
    await render(<CourseHarness repository={repository} />);

    await fireEvent.changeText(screen.getByTestId('course-name'), 'Outro nome');
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(await screen.findByText(t.catalog.networkError)).toBeOnTheScreen();
  });

  it('disables writing offline (§83)', async () => {
    await render(<CourseHarness offline />);

    expect(screen.getByTestId('catalog-save')).toBeDisabled();
    expect(screen.getByText(t.offline.banner)).toBeOnTheScreen();
  });

  describe('another ADMIN saves while the form is open', () => {
    it('updates untouched fields silently when nothing was changed here', async () => {
      const { rerender } = await render(<CourseHarness />);

      const newer = { ...alfa, acronym: 'ALF', version: 4 };
      await rerender(<CourseHarness item={newer} items={[newer]} />);

      expect(screen.getByDisplayValue('ALF')).toBeOnTheScreen();
      expect(screen.queryByText(t.catalog.versionMismatch)).toBeNull();
    });

    it('shows the version banner when the form had changes', async () => {
      const { rerender } = await render(<CourseHarness />);
      await fireEvent.changeText(screen.getByTestId('course-name'), 'Nome digitado');

      const newer = { ...alfa, acronym: 'ALF', version: 4 };
      await rerender(<CourseHarness item={newer} items={[newer]} />);

      expect(screen.getByText(t.catalog.versionMismatch)).toBeOnTheScreen();
      expect(screen.getByDisplayValue('Nome digitado')).toBeOnTheScreen();
      expect(screen.getByDisplayValue('ALF')).toBeOnTheScreen();
    });

    it('stays quiet when the newer version is the one saved from here', async () => {
      const { rerender } = await render(<CourseHarness />);
      await fireEvent.changeText(screen.getByTestId('course-name'), ' Curso Alfa 2 ');

      const saved = { ...alfa, name: 'Curso Alfa 2', version: 4 };
      await rerender(<CourseHarness item={saved} items={[saved]} />);

      expect(screen.queryByText(t.catalog.versionMismatch)).toBeNull();
    });
  });

  describe('deactivation (P40)', () => {
    it('keeps "Desativar" busy until the impact arrives', async () => {
      const { repository } = fakeCatalogRepository<Course>();
      let answer: (count: number) => void = () => undefined;
      repository.deactivationImpact.mockReturnValue(
        new Promise<number>((resolve) => {
          answer = resolve;
        }),
      );
      await render(<CourseHarness repository={repository} />);

      await fireEvent.press(screen.getByText(t.courses.deactivate));
      expect(await screen.findByText(t.catalog.impactLoading)).toBeOnTheScreen();
      const confirm = screen.getByRole('button', { name: t.catalog.deactivateConfirm });
      expect(confirm).toBeDisabled();
      await fireEvent.press(confirm);
      expect(repository.update).not.toHaveBeenCalled();

      await act(async () => answer(2));
      expect(screen.getByText(t.courses.deactivateImpact(2))).toBeOnTheScreen();
      expect(screen.getByRole('button', { name: t.catalog.deactivateConfirm })).toBeEnabled();
    });

    it('puts the switch back when "Desativar" meets an invalid form', async () => {
      const { repository } = fakeCatalogRepository<Course>();
      await render(<CourseHarness repository={repository} />);

      await fireEvent.changeText(screen.getByTestId('course-name'), '');
      await fireEvent.press(screen.getByText(t.courses.deactivate));

      expect(screen.getByText(t.catalog.errors.required)).toBeOnTheScreen();
      expect(screen.getByTestId('catalog-active')).toHaveProp('value', true);
      expect(repository.deactivationImpact).not.toHaveBeenCalled();
    });

    it('puts the switch back when the deactivation fails', async () => {
      const { repository } = fakeCatalogRepository<Course>();
      repository.update.mockRejectedValue(new NetworkError());
      await render(<CourseHarness repository={repository} />);

      await fireEvent.press(screen.getByText(t.courses.deactivate));
      await fireEvent.press(
        await screen.findByRole('button', { name: t.catalog.deactivateConfirm }),
      );

      expect(await screen.findByText(t.catalog.networkError)).toBeOnTheScreen();
      expect(screen.getByTestId('catalog-active')).toHaveProp('value', true);
    });

    it('without future substitutions asks with the first sentence only', async () => {
      const { repository } = fakeCatalogRepository<Course>();
      const onDone = jest.fn();
      await render(<CourseHarness repository={repository} onDone={onDone} />);

      await fireEvent.press(screen.getByText(t.courses.deactivate));

      expect(await screen.findByText('Desativar Curso Alfa?')).toBeOnTheScreen();
      expect(screen.getByText(t.courses.deactivateText)).toBeOnTheScreen();
      await waitFor(() => expect(repository.deactivationImpact).toHaveBeenCalledWith('c-alfa'));
      expect(screen.queryByText(/substituições? futuras? usa/)).toBeNull();

      await fireEvent.press(screen.getByText(t.catalog.deactivateConfirm));
      await waitFor(() =>
        expect(onDone).toHaveBeenCalledWith('Curso Curso Alfa desativado.', 'c-alfa'),
      );
      expect(repository.update).toHaveBeenCalledWith('c-alfa', 3, { isActive: false });
    });

    it('shows the impact, then the review dialog after saving', async () => {
      const { repository } = fakeCatalogRepository<Course>();
      repository.deactivationImpact.mockResolvedValue(3);
      const onDone = jest.fn();
      const onViewFlagged = jest.fn();
      await render(
        <CourseHarness repository={repository} onDone={onDone} onViewFlagged={onViewFlagged} />,
      );

      await fireEvent(screen.getByTestId('catalog-active'), 'valueChange', false);
      await fireEvent.press(screen.getByTestId('catalog-save'));
      expect(await screen.findByText(t.courses.deactivateImpact(3))).toBeOnTheScreen();

      await fireEvent.press(screen.getByText(t.catalog.deactivateConfirm));
      expect(await screen.findByText(t.catalog.flaggedText(3))).toBeOnTheScreen();
      expect(onDone).not.toHaveBeenCalled();

      await fireEvent.press(screen.getByText(t.catalog.viewSubstitutions));
      expect(onDone).toHaveBeenCalledWith('Curso Curso Alfa desativado.', 'c-alfa');
      expect(onViewFlagged).toHaveBeenCalled();
    });

    it('going back keeps the course active', async () => {
      const { repository } = fakeCatalogRepository<Course>();
      await render(<CourseHarness repository={repository} />);

      await fireEvent.press(screen.getByText(t.courses.deactivate));
      await fireEvent.press(await screen.findByText(t.catalog.back));

      expect(screen.getByTestId('catalog-active')).toHaveProp('value', true);
      expect(repository.update).not.toHaveBeenCalled();
    });

    it('still lets the ADMIN confirm when the impact cannot be read', async () => {
      const { repository } = fakeCatalogRepository<Course>();
      repository.deactivationImpact.mockRejectedValue(new NetworkError());
      await render(<CourseHarness repository={repository} />);

      await fireEvent.press(screen.getByText(t.courses.deactivate));

      expect(await screen.findByText(t.catalog.impactError)).toBeOnTheScreen();
    });
  });

  it('reactivates an inactive course at once', async () => {
    const inactive = { ...alfa, isActive: false };
    const { repository } = fakeCatalogRepository<Course>();
    const onDone = jest.fn();
    await render(
      <CourseHarness item={inactive} items={[inactive]} repository={repository} onDone={onDone} />,
    );

    expect(screen.queryByText(t.courses.deactivate)).toBeNull();
    await fireEvent.press(screen.getByText(t.courses.reactivate));

    await waitFor(() =>
      expect(onDone).toHaveBeenCalledWith('Curso Curso Alfa reativado.', 'c-alfa'),
    );
    expect(repository.update).toHaveBeenCalledWith('c-alfa', 3, { isActive: true });
  });
});

function ClassHarness({
  mode,
  item = null,
  items = [],
  courses = [],
  repository = fakeCatalogRepository<SchoolClass>().repository,
}: {
  mode: 'create' | 'edit';
  item?: SchoolClass | null;
  items?: SchoolClass[];
  courses?: Course[];
  repository?: ReturnType<typeof fakeCatalogRepository<SchoolClass>>['repository'];
}) {
  const model = useCatalogFormModel({
    mode,
    item,
    items,
    spec: classSpec(2026),
    repository,
    onDone: jest.fn(),
    onOpenExisting: jest.fn(),
  });
  return (
    <CatalogFormScreen
      mode={mode}
      model={model}
      name={model.base?.name ?? ''}
      texts={t.classes}
      offline={false}
      onViewFlagged={jest.fn()}
    >
      <ClassFields model={model} mode={mode} courses={courses} />
    </CatalogFormScreen>
  );
}

describe('class form (ADM-05)', () => {
  const courses = [
    makeCourse({ id: 'c-alfa', name: 'Curso Alfa' }),
    makeCourse({ id: 'c-off', name: 'Curso Desativado', isActive: false }),
  ];

  it('creates a class choosing an active course, the year and the semester', async () => {
    const { repository } = fakeCatalogRepository<SchoolClass>();
    await render(<ClassHarness mode="create" courses={courses} repository={repository} />);

    expect(screen.getByDisplayValue('2026')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('class-course'));
    expect(screen.queryByText('Curso Desativado')).toBeNull();
    await fireEvent.press(screen.getByTestId('option-c-alfa'));
    await fireEvent.changeText(screen.getByTestId('class-name'), '1º Ano');
    await fireEvent.press(screen.getByTestId('class-semester'));
    await fireEvent.press(screen.getByTestId('option-2'));
    await fireEvent.press(screen.getByTestId('catalog-save'));

    await waitFor(() =>
      expect(repository.create).toHaveBeenCalledWith({
        courseId: 'c-alfa',
        name: '1º Ano',
        year: 2026,
        semester: 2,
      }),
    );
  });

  it('requires the course and a valid year', async () => {
    const { repository } = fakeCatalogRepository<SchoolClass>();
    await render(<ClassHarness mode="create" courses={courses} repository={repository} />);

    await fireEvent.changeText(screen.getByTestId('class-name'), '1º Ano');
    await fireEvent.changeText(screen.getByTestId('class-year'), '1999');
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(screen.getByText(t.catalog.errors.required)).toBeOnTheScreen();
    expect(screen.getByText(t.classes.errors.yearRange)).toBeOnTheScreen();
    expect(repository.create).not.toHaveBeenCalled();
  });

  it('marks the course when the API says it became inactive', async () => {
    const { repository } = fakeCatalogRepository<SchoolClass>();
    repository.create.mockRejectedValue(problem(409, 'INACTIVE_REFERENCE'));
    await render(<ClassHarness mode="create" courses={courses} repository={repository} />);

    await fireEvent.press(screen.getByTestId('class-course'));
    await fireEvent.press(screen.getByTestId('option-c-alfa'));
    await fireEvent.changeText(screen.getByTestId('class-name'), '1º Ano');
    await fireEvent.press(screen.getByTestId('catalog-save'));

    expect(await screen.findByText(t.classes.courseInactive)).toBeOnTheScreen();
  });

  it('asks to reactivate the course first when reactivating its class is refused (C-03)', async () => {
    const schoolClass = makeClass({ id: 'k1', courseName: 'Curso Alfa', isActive: false });
    const { repository } = fakeCatalogRepository<SchoolClass>();
    repository.update.mockRejectedValue(problem(409, 'INACTIVE_REFERENCE'));
    await render(
      <ClassHarness mode="edit" item={schoolClass} items={[schoolClass]} repository={repository} />,
    );

    await fireEvent.press(screen.getByText(t.classes.reactivate));

    expect(await screen.findByText(t.classes.reactivateCourseFirst)).toBeOnTheScreen();
    expect(screen.getByTestId('catalog-active')).toHaveProp('value', false);
  });

  it('shows the course name of the class before the courses load', async () => {
    const schoolClass = makeClass({ id: 'k1', courseName: 'Curso Alfa' });
    await render(<ClassHarness mode="edit" item={schoolClass} items={[schoolClass]} />);

    expect(screen.getByDisplayValue('Curso Alfa')).toBeOnTheScreen();
  });

  it('keeps the course read-only when editing and never patches it', async () => {
    const schoolClass = makeClass({ id: 'k1', courseId: 'c-alfa', name: '1º Ano', semester: 1 });
    const { repository } = fakeCatalogRepository<SchoolClass>();
    await render(
      <ClassHarness
        mode="edit"
        item={schoolClass}
        items={[schoolClass]}
        courses={courses}
        repository={repository}
      />,
    );

    expect(screen.getByTestId('class-course')).toBeDisabled();
    expect(screen.getByText(t.classes.courseLocked)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('class-semester'));
    await fireEvent.press(screen.getByTestId('option-none'));
    await fireEvent.press(screen.getByTestId('catalog-save'));

    await waitFor(() =>
      expect(repository.update).toHaveBeenCalledWith('k1', 1, { semester: null }),
    );
  });

  it('names the class that already exists in the course and year', async () => {
    const existing = makeClass({ id: 'k1', courseId: 'c-alfa', name: '1º Ano', year: 2026 });
    const { repository } = fakeCatalogRepository<SchoolClass>();
    repository.create.mockRejectedValue(problem(409, 'DUPLICATE_RESOURCE'));
    await render(
      <ClassHarness mode="create" items={[existing]} courses={courses} repository={repository} />,
    );

    await fireEvent.press(screen.getByTestId('class-course'));
    await fireEvent.press(screen.getByTestId('option-c-alfa'));
    await fireEvent.changeText(screen.getByTestId('class-name'), '1º  ano');
    await act(async () => {
      fireEvent.press(screen.getByTestId('catalog-save'));
    });

    expect(await screen.findByText(t.classes.duplicateOf('1º Ano'))).toBeOnTheScreen();
  });
});

describe('subject form (ADM-06)', () => {
  it('has only the name and saves it', async () => {
    const subject = makeSubject({ id: 's1', name: 'Matemática I', version: 2 });
    const { repository } = fakeCatalogRepository<Subject>();
    function Harness() {
      const model = useCatalogFormModel({
        mode: 'edit',
        item: subject,
        items: [subject],
        spec: subjectSpec,
        repository,
        onDone: jest.fn(),
        onOpenExisting: jest.fn(),
      });
      return (
        <CatalogFormScreen
          mode="edit"
          model={model}
          name={subject.name}
          texts={t.subjects}
          offline={false}
          onViewFlagged={jest.fn()}
        >
          <SubjectFields model={model} />
        </CatalogFormScreen>
      );
    }
    await render(<Harness />);

    expect(screen.getByText(t.subjects.deactivate)).toBeOnTheScreen();
    await fireEvent.changeText(screen.getByTestId('subject-name'), 'Matemática II');
    await fireEvent.press(screen.getByTestId('catalog-save'));

    await waitFor(() =>
      expect(repository.update).toHaveBeenCalledWith('s1', 2, {
        name: 'Matemática II',
        isActive: undefined,
      }),
    );
  });
});
