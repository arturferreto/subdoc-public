import { fireEvent, render, screen } from '@testing-library/react-native';
import GraduationCap from 'lucide-react-native/icons/graduation-cap';
import { Text } from 'react-native';

import { t } from '@/presentation/i18n';

import { CatalogListScreen, type CatalogListScreenProps } from '../CatalogListScreen';

jest.mock('@/firebase', () => ({}));

const base: CatalogListScreenProps = {
  list: { status: 'ready', total: 2, active: 1 },
  sections: [
    {
      key: 'courses',
      title: null,
      rows: [{ id: 'c1', title: 'Curso Alfa', subtitle: 'ALFA · 2 turmas', inactive: false }],
    },
  ],
  query: '',
  onQueryChange: jest.fn(),
  showInactive: false,
  onShowInactiveChange: jest.fn(),
  offline: false,
  highlightId: null,
  onOpen: jest.fn(),
  onRetry: jest.fn(),
  errorPrefix: 'ERR-COURSES',
  empty: {
    icon: GraduationCap,
    title: t.courses.emptyTitle,
    text: t.courses.emptyText,
    action: <Text>novo</Text>,
  },
};

const noRows = [{ key: 'courses', title: null, rows: [] }];

describe('CatalogListScreen (ADM-04..06)', () => {
  it('shows the loading state', async () => {
    await render(<CatalogListScreen {...base} list={{ status: 'loading' }} sections={[]} />);
    expect(screen.getByText(t.states.loading)).toBeOnTheScreen();
  });

  it('shows the error with the support code and retries', async () => {
    const onRetry = jest.fn();
    await render(
      <CatalogListScreen
        {...base}
        list={{ status: 'error', code: 'firestore/unavailable' }}
        onRetry={onRetry}
      />,
    );
    expect(screen.getByText('ERR-COURSES-firestore/unavailable')).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.states.retry));
    expect(onRetry).toHaveBeenCalled();
  });

  it('lists rows with subtitle and opens one', async () => {
    const onOpen = jest.fn();
    await render(<CatalogListScreen {...base} onOpen={onOpen} />);
    expect(screen.getByText('ALFA · 2 turmas')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('row-c1'));
    expect(onOpen).toHaveBeenCalledWith('c1');
  });

  it('tags inactive rows and shows group titles', async () => {
    await render(
      <CatalogListScreen
        {...base}
        sections={[
          {
            key: 'c1',
            title: 'Curso Alfa',
            rows: [{ id: 'k1', title: '1º Ano', subtitle: '2026', inactive: true }],
          },
        ]}
      />,
    );
    expect(screen.getByText('Curso Alfa')).toBeOnTheScreen();
    expect(screen.getByText(t.catalog.inactive)).toBeOnTheScreen();
  });

  it('shows the empty register with its action and no filter', async () => {
    await render(
      <CatalogListScreen
        {...base}
        list={{ status: 'ready', total: 0, active: 0 }}
        sections={noRows}
      />,
    );
    expect(screen.getByText(t.courses.emptyTitle)).toBeOnTheScreen();
    expect(screen.getByText('novo')).toBeOnTheScreen();
    expect(screen.queryByTestId('show-inactive')).toBeNull();
  });

  it('offers to clear a search without results', async () => {
    const onQueryChange = jest.fn();
    await render(
      <CatalogListScreen {...base} query="zzz" sections={noRows} onQueryChange={onQueryChange} />,
    );
    expect(screen.getByText(t.catalog.noResultsTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getByText(t.catalog.clearSearch));
    expect(onQueryChange).toHaveBeenCalledWith('');
  });

  it('offers "Mostrar inativos" when every record is inactive', async () => {
    const onShowInactiveChange = jest.fn();
    await render(
      <CatalogListScreen
        {...base}
        list={{ status: 'ready', total: 1, active: 0 }}
        sections={noRows}
        onShowInactiveChange={onShowInactiveChange}
      />,
    );
    expect(screen.getByText(t.catalog.allInactiveTitle)).toBeOnTheScreen();
    await fireEvent.press(screen.getAllByText(t.catalog.showInactive).at(-1)!);
    expect(onShowInactiveChange).toHaveBeenCalledWith(true);
  });

  it('keeps the data with the offline banner', async () => {
    await render(<CatalogListScreen {...base} offline />);
    expect(screen.getByText(t.offline.banner)).toBeOnTheScreen();
    expect(screen.getByText('Curso Alfa')).toBeOnTheScreen();
  });
});
