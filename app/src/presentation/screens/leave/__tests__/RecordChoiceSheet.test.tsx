import { fireEvent, render, screen } from '@testing-library/react-native';

import { t } from '@/presentation/i18n';

import { RecordChoiceSheet } from '../RecordChoiceSheet';

const mockPush = jest.fn();
jest.mock('expo-router', () => ({ useRouter: () => ({ push: mockPush }) }));

const texts = t.leave.choice;

beforeEach(() => {
  mockPush.mockClear();
});

describe('RecordChoiceSheet (V-06, 1A)', () => {
  it('asks what to record, and reads each option with its description, one lesson first', async () => {
    await render(<RecordChoiceSheet isAdmin={false} onClose={jest.fn()} />);

    expect(screen.getByRole('header', { name: texts.title })).toBeOnTheScreen();
    const options = screen
      .getAllByRole('button')
      .map((button) => button.props.accessibilityLabel as string)
      .filter((label) => label !== t.leave.close);
    expect(options).toEqual([
      `${texts.lesson}, ${texts.lessonText}`,
      `${texts.leave}, ${texts.leaveText}`,
    ]);
  });

  it('closes and opens the form of one lesson', async () => {
    const onClose = jest.fn();
    await render(<RecordChoiceSheet isAdmin={false} onClose={onClose} />);

    await fireEvent.press(screen.getByTestId('new-lesson'));

    expect(onClose).toHaveBeenCalled();
    expect(mockPush).toHaveBeenCalledWith('/substitutions/new');
  });

  it('closes and opens the leave wizard', async () => {
    const onClose = jest.fn();
    await render(<RecordChoiceSheet isAdmin={false} onClose={onClose} />);

    await fireEvent.press(screen.getByTestId('new-leave'));

    expect(onClose).toHaveBeenCalled();
    expect(mockPush).toHaveBeenCalledWith('/leaves/new');
  });

  it('tells an ADMIN that the leave asks for the person too', async () => {
    await render(<RecordChoiceSheet isAdmin onClose={jest.fn()} />);

    expect(screen.getByText(texts.leaveTextOther)).toBeOnTheScreen();
    expect(screen.queryByText(texts.leaveText)).toBeNull();
  });

  it('closes without opening anything', async () => {
    const onClose = jest.fn();
    await render(<RecordChoiceSheet isAdmin={false} onClose={onClose} />);

    await fireEvent.press(screen.getAllByRole('button', { name: t.leave.close }).at(-1)!);

    expect(onClose).toHaveBeenCalled();
    expect(mockPush).not.toHaveBeenCalled();
  });
});
