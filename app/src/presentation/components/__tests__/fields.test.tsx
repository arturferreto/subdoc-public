import { render, screen } from '@testing-library/react-native';

import { t } from '@/presentation/i18n';

import { DateField } from '../DateField';
import { SelectField } from '../SelectField';
import { TextField } from '../TextField';

describe('a field with an error, for a screen reader', () => {
  it('reads the error as the hint of the three kinds of field', async () => {
    await render(
      <>
        <TextField testID="name" label="Nome" value="" error="Informe o nome." />
        <SelectField
          testID="course"
          label="Curso"
          value={null}
          valueLabel={null}
          placeholder="Escolha o curso"
          options={[]}
          closeLabel="Fechar"
          emptyText="Nenhum curso"
          onChange={jest.fn()}
          error="Escolha um curso."
        />
        <DateField
          testID="date"
          label="Data"
          value={null}
          placeholder={t.calendarSheet.placeholder}
          initialMonth={{ year: 2026, month: 10 }}
          today="2026-10-14"
          texts={t.calendarSheet}
          onChange={jest.fn()}
          error="Escolha a data."
        />
      </>,
    );

    expect(screen.getByTestId('name')).toHaveProp('accessibilityHint', 'Informe o nome.');
    expect(screen.getByTestId('course')).toHaveProp('accessibilityHint', 'Escolha um curso.');
    expect(screen.getByTestId('date')).toHaveProp('accessibilityHint', 'Escolha a data.');
  });

  it('keeps the message line without a message, so an error does not push the form down', async () => {
    await render(
      <>
        <TextField testID="name" label="Nome" value="" />
        <SelectField
          testID="course"
          label="Curso"
          value={null}
          valueLabel={null}
          placeholder="Escolha o curso"
          options={[]}
          closeLabel="Fechar"
          emptyText="Nenhum curso"
          onChange={jest.fn()}
        />
        <DateField
          testID="date"
          label="Data"
          value={null}
          placeholder={t.calendarSheet.placeholder}
          initialMonth={{ year: 2026, month: 10 }}
          today="2026-10-14"
          texts={t.calendarSheet}
          onChange={jest.fn()}
        />
      </>,
    );

    for (const id of ['name', 'course', 'date']) {
      expect(screen.getByTestId(`${id}-message`)).toHaveStyle({ minHeight: 20, marginTop: -4 });
    }
  });

  it('gives the links in that line 44 of touch that never reach the box above', async () => {
    await render(
      <>
        <TextField label="Nome" value="" action={{ label: 'Abrir cadastro', onPress: jest.fn() }} />
        <DateField
          testID="date"
          label="Data"
          value="2026-10-14"
          placeholder={t.calendarSheet.placeholder}
          initialMonth={{ year: 2026, month: 10 }}
          today="2026-10-14"
          texts={t.calendarSheet}
          onChange={jest.fn()}
          clear={{ label: 'Limpar', onClear: jest.fn() }}
        />
      </>,
    );
    const slop = { top: 4, bottom: 20, left: 12, right: 12 };

    expect(screen.getByTestId('date-clear')).toHaveProp('hitSlop', slop);
    expect(screen.getByRole('button', { name: 'Abrir cadastro' })).toHaveProp('hitSlop', slop);
  });
});
