import { t } from '..';

const texts = t.imports;

describe('import texts (ADM-10)', () => {
  it('counts what is registered with the gender of the noun', () => {
    expect(texts.registered('USERS', 58)).toBe('58 cadastrados');
    expect(texts.registered('SUBJECTS', 63)).toBe('63 cadastradas');
    expect(texts.registered('COURSES', 1)).toBe('1 cadastrado');
    expect(texts.needsFirst('CLASSES')).toBe('Importe Turmas antes');
  });

  it('asks before writing, with what each line does', () => {
    expect(texts.confirmTitle('CLASSES', 14)).toBe('Importar 14 turmas?');
    expect(texts.confirmText(12, 2, 1)).toBe(
      '12 novas e 2 atualizações. A linha sem mudança fica como está. Esta ação grava os dados.',
    );
    expect(texts.confirmText(1, 0, 3)).toBe(
      '1 nova. As 3 linhas sem mudança ficam como estão. Esta ação grava os dados.',
    );
  });

  it('sums up the result', () => {
    expect(texts.doneTitle('CLASSES', 14)).toBe('14 turmas importadas');
    expect(texts.doneTitle('COURSES', 1)).toBe('1 curso importado');
    expect(texts.doneText(12, 2, 1)).toBe('12 novas, 2 atualizadas e 1 sem mudança.');
    expect(texts.doneText(3, 0, 0)).toBe('3 novas.');
  });

  it('says how much a stopped write already holds', () => {
    expect(texts.partialText('CLASSES', 9, 14)).toBe(
      'Confirmar de novo continua sem duplicar. Já foram gravadas 9 de 14 turmas; as outras 5 entram na próxima tentativa.',
    );
    expect(texts.partialText('TIME_SLOTS', 1, 2)).toBe(
      'Confirmar de novo continua sem duplicar. Já foi gravado 1 de 2 horários; o outro entra na próxima tentativa.',
    );
  });
});
