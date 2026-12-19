import { fireEvent, render, screen, waitFor, within } from '@testing-library/react-native';

import { ApiError, NetworkError } from '@/domain/errors';
import type { SubjectOffering } from '@/domain/models/academic';
import { t } from '@/presentation/i18n';
import { fakeCatalogRepository, makeClass, makeOffering, makeSubject } from '@/test-utils/catalog';

import {
  offerableSubjects,
  OfferingsSection,
  type OfferingsSectionProps,
} from '../OfferingsSection';

jest.mock('@/firebase', () => ({}));

const schoolClass = makeClass({ id: 'k1', name: '2º Ano' });
const subjects = [
  makeSubject({ id: 's-fis', name: 'Física' }),
  makeSubject({ id: 's-mat', name: 'Matemática' }),
  makeSubject({ id: 's-qui', name: 'Química' }),
  makeSubject({ id: 's-soc', name: 'Sociologia' }),
  makeSubject({ id: 's-des', name: 'Desenho', isActive: false }),
];
const offerings = [
  makeOffering({ id: 'k1__s-mat', classId: 'k1', subjectId: 's-mat', subjectName: 'Matemática' }),
  makeOffering({
    id: 'k1__s-soc',
    classId: 'k1',
    subjectId: 's-soc',
    subjectName: 'Sociologia',
    isActive: false,
  }),
  makeOffering({
    id: 'k1__s-des',
    classId: 'k1',
    subjectId: 's-des',
    subjectName: 'Desenho',
    isActive: false,
  }),
  makeOffering({ id: 'k9__s-fis', classId: 'k9', subjectId: 's-fis', subjectName: 'Física' }),
];

function setup(overrides: Partial<OfferingsSectionProps> = {}) {
  const { repository } = fakeCatalogRepository<SubjectOffering>();
  const props: OfferingsSectionProps = {
    schoolClass,
    offerings,
    subjects,
    repository,
    offline: false,
    onToast: jest.fn(),
    onViewFlagged: jest.fn(),
    ...overrides,
  };
  return { props, repository: props.repository as typeof repository };
}

describe('offerableSubjects', () => {
  it('offers active subjects without an active offering in the class, by name', () => {
    expect(offerableSubjects(subjects, offerings.slice(0, 3)).map((s) => s.id)).toEqual([
      's-fis',
      's-qui',
      's-soc',
    ]);
  });
});

describe('OfferingsSection (ADM-05)', () => {
  it('lists the offerings of the class with their state', async () => {
    const { props } = setup();
    await render(<OfferingsSection {...props} />);

    expect(screen.getByText('Disciplinas ofertadas · 1')).toBeOnTheScreen();
    expect(screen.queryByText('Física')).toBeNull();
    expect(screen.getByTestId('offering-k1__s-mat')).toHaveProp('value', true);
    expect(screen.getByText(t.offerings.inactive)).toBeOnTheScreen();
    expect(screen.getByText(t.offerings.subjectInactive)).toBeOnTheScreen();
    expect(screen.getByTestId('offering-k1__s-des')).toBeDisabled();
  });

  it('reactivates an offering at once', async () => {
    const { props, repository } = setup();
    await render(<OfferingsSection {...props} />);

    await fireEvent(screen.getByTestId('offering-k1__s-soc'), 'valueChange', true);

    await waitFor(() =>
      expect(repository.update).toHaveBeenCalledWith('k1__s-soc', 1, { isActive: true }),
    );
    expect(props.onToast).toHaveBeenCalledWith(t.offerings.toastReactivated('Sociologia'));
  });

  it('asks before deactivating, with the impact, then shows the review dialog', async () => {
    const { props, repository } = setup();
    repository.deactivationImpact.mockResolvedValue(2);
    await render(<OfferingsSection {...props} />);

    await fireEvent(screen.getByTestId('offering-k1__s-mat'), 'valueChange', false);
    expect(await screen.findByText('Desativar Matemática na turma 2º Ano?')).toBeOnTheScreen();
    expect(await screen.findByText(t.offerings.deactivateImpact(2))).toBeOnTheScreen();

    await fireEvent.press(screen.getByRole('button', { name: t.catalog.deactivateConfirm }));
    await waitFor(() =>
      expect(repository.update).toHaveBeenCalledWith('k1__s-mat', 1, { isActive: false }),
    );
    expect(await screen.findByText(t.catalog.flaggedText(2))).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.catalog.viewSubstitutions));
    expect(props.onViewFlagged).toHaveBeenCalled();
  });

  it('turns a 412 into an error toast', async () => {
    const { props, repository } = setup();
    repository.update.mockRejectedValue(new ApiError(412, 'VERSION_MISMATCH'));
    await render(<OfferingsSection {...props} />);

    await fireEvent(screen.getByTestId('offering-k1__s-soc'), 'valueChange', true);

    await waitFor(() =>
      expect(props.onToast).toHaveBeenCalledWith(t.offerings.versionMismatch, 'error'),
    );
  });

  it('adds several subjects from the sheet', async () => {
    const { props, repository } = setup();
    await render(<OfferingsSection {...props} />);

    await fireEvent.press(screen.getByTestId('offerings-add'));
    expect(screen.getByText('Adicionar disciplina à turma 2º Ano')).toBeOnTheScreen();
    expect(screen.getByTestId('checklist-confirm')).toBeDisabled();
    expect(screen.queryByTestId('option-s-mat')).toBeNull();
    expect(screen.queryByTestId('option-s-des')).toBeNull();
    await fireEvent.press(screen.getByTestId('option-s-fis'));
    await fireEvent.press(screen.getByTestId('option-s-soc'));
    expect(
      within(screen.getByTestId('checklist-confirm')).getByText('Adicionar 2 disciplinas'),
    ).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('checklist-confirm'));

    await waitFor(() => expect(props.onToast).toHaveBeenCalledWith('2 disciplinas adicionadas.'));
    expect(repository.create).toHaveBeenNthCalledWith(1, { classId: 'k1', subjectId: 's-fis' });
    expect(repository.create).toHaveBeenNthCalledWith(2, { classId: 'k1', subjectId: 's-soc' });
  });

  it('counts an already active offering as added and reports real failures', async () => {
    const { props, repository } = setup();
    repository.create
      .mockRejectedValueOnce(new ApiError(409, 'DUPLICATE_RESOURCE'))
      .mockRejectedValueOnce(new NetworkError());
    await render(<OfferingsSection {...props} />);

    await fireEvent.press(screen.getByTestId('offerings-add'));
    await fireEvent.press(screen.getByTestId('option-s-fis'));
    await fireEvent.press(screen.getByTestId('option-s-qui'));
    await fireEvent.press(screen.getByTestId('checklist-confirm'));

    await waitFor(() =>
      expect(props.onToast).toHaveBeenCalledWith(t.offerings.toastAddFailed(1), 'error'),
    );
  });

  it('explains a refused reactivation (409 INACTIVE_REFERENCE, C-03)', async () => {
    const { props, repository } = setup();
    repository.update.mockRejectedValue(new ApiError(409, 'INACTIVE_REFERENCE'));
    await render(<OfferingsSection {...props} />);

    await fireEvent(screen.getByTestId('offering-k1__s-soc'), 'valueChange', true);

    await waitFor(() =>
      expect(props.onToast).toHaveBeenCalledWith(t.offerings.inactiveReference, 'error'),
    );
    expect(screen.getByTestId('offering-k1__s-soc')).toHaveProp('value', false);
  });

  it('keeps the saved value until the listener brings the new version', async () => {
    const { props } = setup();
    const { rerender } = await render(<OfferingsSection {...props} />);

    await fireEvent(screen.getByTestId('offering-k1__s-soc'), 'valueChange', true);
    await waitFor(() => expect(screen.getByTestId('offering-k1__s-soc')).toBeEnabled());
    expect(screen.getByTestId('offering-k1__s-soc')).toHaveProp('value', true);

    const changed = offerings.map((offering) =>
      offering.id === 'k1__s-soc' ? { ...offering, version: 2, isActive: false } : offering,
    );
    await rerender(<OfferingsSection {...props} offerings={changed} />);
    expect(screen.getByTestId('offering-k1__s-soc')).toHaveProp('value', false);
  });

  it('disables every change offline', async () => {
    const { props } = setup({ offline: true });
    await render(<OfferingsSection {...props} />);

    expect(screen.getByTestId('offerings-add')).toBeDisabled();
    expect(screen.getByTestId('offering-k1__s-mat')).toBeDisabled();
  });

  it('shows the empty state of a class without offerings', async () => {
    const { props } = setup({ offerings: [] });
    await render(<OfferingsSection {...props} />);

    expect(screen.getByText(t.offerings.emptyText)).toBeOnTheScreen();
  });

  it('blocks new and reactivated offerings of an inactive class', async () => {
    const { props } = setup({ schoolClass: { ...schoolClass, isActive: false } });
    await render(<OfferingsSection {...props} />);

    expect(screen.getByText(t.offerings.classInactive)).toBeOnTheScreen();
    expect(screen.getByTestId('offerings-add')).toBeDisabled();
    expect(screen.getByTestId('offering-k1__s-soc')).toBeDisabled();
    expect(screen.getByTestId('offering-k1__s-mat')).toBeEnabled();
  });

  it('shows the requested value and keeps each row disabled while it saves', async () => {
    const { props, repository } = setup();
    repository.update.mockReturnValue(new Promise(() => undefined));
    await render(<OfferingsSection {...props} />);

    await fireEvent(screen.getByTestId('offering-k1__s-soc'), 'valueChange', true);

    expect(screen.getByTestId('offering-k1__s-soc')).toHaveProp('value', true);
    expect(screen.getByTestId('offering-k1__s-soc')).toBeDisabled();
    expect(screen.getByTestId('offering-k1__s-mat')).toBeEnabled();
  });
});
