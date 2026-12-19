import { fireEvent, render, screen } from '@testing-library/react-native';

import { t } from '@/presentation/i18n';

import { DateField } from '../DateField';

const base = {
  label: 'Data',
  placeholder: t.calendarSheet.placeholder,
  initialMonth: { year: 2026, month: 10 },
  today: '2026-10-14',
  texts: t.calendarSheet,
};

describe('DateField and CalendarSheet', () => {
  it('opens on the month, picks a day and confirms it', async () => {
    const onChange = jest.fn();
    await render(<DateField {...base} testID="date" value={null} onChange={onChange} />);

    expect(screen.getByText(t.calendarSheet.placeholder)).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('date'));
    expect(screen.getByText('outubro de 2026')).toBeOnTheScreen();
    expect(screen.getByTestId('calendar-confirm')).toBeDisabled();

    await fireEvent.press(screen.getByTestId('day-2026-10-17'));
    await fireEvent.press(screen.getByTestId('calendar-confirm'));

    expect(onChange).toHaveBeenCalledWith('2026-10-17');
  });

  it('shows the value as "Sáb, 17/10/2026" and opens on its month', async () => {
    await render(<DateField {...base} testID="date" value="2026-12-19" onChange={jest.fn()} />);

    expect(screen.getByText('Sáb, 19/12/2026')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('date'));
    expect(screen.getByText('dezembro de 2026')).toBeOnTheScreen();
  });

  it('moves between months', async () => {
    await render(<DateField {...base} testID="date" value={null} onChange={jest.fn()} />);
    await fireEvent.press(screen.getByTestId('date'));

    await fireEvent.press(screen.getByTestId('calendar-next'));
    await fireEvent.press(screen.getByTestId('calendar-next'));
    expect(screen.getByText('dezembro de 2026')).toBeOnTheScreen();
    await fireEvent.press(screen.getByTestId('calendar-next'));
    expect(screen.getByText('janeiro de 2027')).toBeOnTheScreen();
  });

  it('announces unavailable days with the reason and does not let them be picked', async () => {
    const onChange = jest.fn();
    await render(
      <DateField
        {...base}
        testID="date"
        value={null}
        onChange={onChange}
        dayState={(date) =>
          date === '2026-10-17'
            ? { kind: 'holiday', reason: 'Recesso: Dia do Professor' }
            : date.endsWith('16')
              ? { kind: 'unavailable', reason: 'só sábados' }
              : { kind: 'available' }
        }
      />,
    );
    await fireEvent.press(screen.getByTestId('date'));

    const friday = screen.getByTestId('day-2026-10-16');
    expect(friday).toBeDisabled();
    expect(friday).toHaveProp(
      'accessibilityLabel',
      'sexta-feira, 16 de outubro de 2026, indisponível: só sábados',
    );
    expect(screen.getByTestId('day-2026-10-17')).toHaveProp(
      'accessibilityLabel',
      'sábado, 17 de outubro de 2026, indisponível: Recesso: Dia do Professor',
    );
    await fireEvent.press(friday);
    expect(screen.getByTestId('calendar-confirm')).toBeDisabled();
  });

  it('does not pick days of the neighbour months', async () => {
    await render(<DateField {...base} testID="date" value={null} onChange={jest.fn()} />);
    await fireEvent.press(screen.getByTestId('date'));

    expect(screen.getByTestId('day-2026-09-28')).toBeDisabled();
  });
});
