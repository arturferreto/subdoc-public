import { fireEvent, render, screen } from '@testing-library/react-native';

import { t } from '@/presentation/i18n';
import { makeMe } from '@/test-utils/fixtures';

import { WeekRoute } from '../WeekRoute';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));
let mockMe = makeMe({ id: 'u-me' });
jest.mock('@/presentation/session/SessionContext', () => ({ useMe: () => mockMe }));
jest.mock('@/presentation/session/RepositoriesContext', () => ({
  useRepositories: () => ({ calendarEvents: {} }),
}));
jest.mock('@/services/connectivity', () => ({ useIsOnline: () => true }));
jest.mock('@/services/push', () => ({ openNotificationSettings: jest.fn() }));
jest.mock('@/presentation/hooks/useNow', () => ({
  useNow: () => new Date('2026-10-13T12:00:00Z'),
}));
jest.mock('@/presentation/hooks/useWeekSubstitutions', () => ({
  useWeekSubstitutions: () => ({
    state: { status: 'ready', items: [], fromCache: false },
    retry: jest.fn(),
  }),
}));
jest.mock('@/presentation/hooks/useActionStrips', () => ({
  useActionStrips: () => ({ awaiting: [], toReview: [] }),
}));
jest.mock('@/presentation/hooks/useInactive', () => ({
  useInactive: () => ({ teachers: new Set() }),
}));
jest.mock('@/presentation/hooks/useNotificationsAllowed', () => ({
  useNotificationsOffStrip: () => ({ shown: false, dismiss: jest.fn() }),
}));
jest.mock('@/presentation/hooks/useLiveList', () => ({
  useLiveList: () => ({ state: { status: 'loading' } }),
}));

const texts = t.leave.choice;

beforeEach(() => {
  mockPush.mockClear();
  mockMe = makeMe({ id: 'u-me' });
});

describe('WeekRoute (SUB-01): creating asks first (V-06, 1A)', () => {
  it('opens the choice from the Fab, and the one-lesson row opens the form', async () => {
    await render(<WeekRoute />);

    await fireEvent.press(screen.getByTestId('new-substitution'));
    expect(mockPush).not.toHaveBeenCalled();
    await fireEvent.press(screen.getByTestId('new-lesson'));

    expect(mockPush).toHaveBeenCalledWith('/substitutions/new');
    expect(screen.queryByText(texts.title)).toBeNull();
  });

  it("opens the choice from the empty week's action, and the leave row opens the wizard", async () => {
    await render(<WeekRoute />);

    const action = screen
      .getAllByRole('button', { name: t.screens.newSubstitution })
      .find((button) => button.props.testID !== 'new-substitution');
    await fireEvent.press(action!);
    await fireEvent.press(screen.getByTestId('new-leave'));

    expect(mockPush).toHaveBeenCalledWith('/leaves/new');
  });

  it('tells an ADMIN that the leave asks for the person too', async () => {
    mockMe = makeMe({ id: 'u-admin', role: 'ADMIN' });
    await render(<WeekRoute />);

    await fireEvent.press(screen.getByTestId('new-substitution'));

    expect(screen.getByText(texts.leaveTextOther)).toBeOnTheScreen();
  });

  it('closes the choice without opening anything', async () => {
    await render(<WeekRoute />);

    await fireEvent.press(screen.getByTestId('new-substitution'));
    await fireEvent.press(screen.getAllByRole('button', { name: t.leave.close }).at(-1)!);

    expect(screen.queryByText(texts.title)).toBeNull();
    expect(mockPush).not.toHaveBeenCalled();
  });
});
