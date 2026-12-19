import type { ImportType } from '@/domain/models/import';

interface TypeTexts {
  title: string;
  short: string;
  one: string;
  many: string;
  feminine: boolean;
  columns: readonly string[];
}

const SHIFT = 'shift · turno · MORNING, AFTERNOON ou EVENING';
const LESSON = [
  'course_acronym · sigla do curso · ex.: TI',
  'class_name · nome da turma · ex.: 1º Ano',
  'class_year · ano da turma · ex.: 2027',
  'subject_name · disciplina · ex.: Matemática',
];

const types: Record<ImportType, TypeTexts> = {
  USERS: {
    title: 'Usuários',
    short: 'Usuários',
    one: 'usuário',
    many: 'usuários',
    feminine: false,
    columns: [
      'name · nome completo · ex.: Maria Souza',
      'email · e-mail institucional · ex.: maria.souza@escola.example',
      'role · perfil · TEACHER ou ADMIN',
    ],
  },
  COURSES: {
    title: 'Cursos',
    short: 'Cursos',
    one: 'curso',
    many: 'cursos',
    feminine: false,
    columns: ['name · nome · ex.: Técnico em Informática', 'acronym · sigla · ex.: TI'],
  },
  SUBJECTS: {
    title: 'Disciplinas',
    short: 'Disciplinas',
    one: 'disciplina',
    many: 'disciplinas',
    feminine: true,
    columns: ['name · nome · ex.: Matemática'],
  },
  CLASSES: {
    title: 'Turmas',
    short: 'Turmas',
    one: 'turma',
    many: 'turmas',
    feminine: true,
    columns: [
      'course_acronym · sigla do curso · ex.: TI',
      'name · nome da turma · ex.: 1º Ano',
      'year · ano · ex.: 2027',
      'semester · semestre, opcional · 1 ou 2',
    ],
  },
  SUBJECT_OFFERINGS: {
    title: 'Ofertas (disciplinas da turma)',
    short: 'Ofertas',
    one: 'oferta',
    many: 'ofertas',
    feminine: true,
    columns: LESSON,
  },
  TIME_SLOTS: {
    title: 'Horários (períodos)',
    short: 'Horários',
    one: 'horário',
    many: 'horários',
    feminine: false,
    columns: [
      'name · nome · ex.: 1º período',
      SHIFT,
      'start_time · início · ex.: 07:30',
      'end_time · fim · ex.: 08:20',
      'order · ordem no turno · ex.: 1',
    ],
  },
  TEACHING_SCHEDULES: {
    title: 'Grade',
    short: 'Grade',
    one: 'aula',
    many: 'aulas',
    feminine: true,
    columns: [
      'teacher_email · e-mail do professor · ex.: maria.souza@escola.example',
      ...LESSON,
      'weekday · dia da semana · MONDAY a FRIDAY',
      SHIFT,
      'start_time · início do período · ex.: 07:30',
      'end_time · fim do período · ex.: 08:20',
      'valid_from · início da validade · ex.: 2027-02-22',
      'valid_until · fim da validade, opcional · ex.: 2027-07-09',
    ],
  },
  ACADEMIC_CALENDAR: {
    title: 'Calendário acadêmico',
    short: 'Calendário acadêmico',
    one: 'registro do calendário',
    many: 'registros do calendário',
    feminine: false,
    columns: [
      'record_type · tipo · TERM, HOLIDAY, RECESS ou SCHOOL_SATURDAY',
      'year · ano, nos semestres · ex.: 2027',
      'semester · semestre, nos semestres · 1 ou 2',
      'start_date · início · ex.: 2027-02-22',
      'end_date · fim · ex.: 2027-07-09',
      'description · descrição · ex.: Carnaval',
      'follows_weekday · dia que o sábado letivo segue · MONDAY a FRIDAY',
    ],
  },
  LEGACY_SUBSTITUTIONS: {
    title: 'Substituições antigas',
    short: 'Substituições antigas',
    one: 'substituição antiga',
    many: 'substituições antigas',
    feminine: true,
    columns: [
      'requester_email · e-mail de quem pediu · ex.: maria.souza@escola.example',
      ...LESSON,
      'date · data da aula · ex.: 2026-03-02',
      SHIFT,
      'time_slots · períodos · ex.: 07:30-08:20, 08:20-09:10',
      'substitution_type · modalidade · ACTIVITY_APPLICATION ou CLASS_SWAP',
      'substitute_email · e-mail do substituto ou do professor da troca',
      'swap_subject_name · disciplina da troca, só nas trocas',
      'swap_date · data da aula da troca, só nas trocas',
      'swap_time_slots · períodos da troca, só nas trocas',
      'status · COMPLETED ou CANCELLED',
      'justification · justificativa',
      'cancellation_reason · motivo, só nas canceladas',
    ],
  },
};

const count = (n: number, one: string, many: string) => (n === 1 ? `1 ${one}` : `${n} ${many}`);

export const importTexts = {
  title: 'Importação CSV',
  types,
  noun: (type: ImportType, n: number) => count(n, types[type].one, types[type].many),
  intro:
    'Importe na ordem: cada tipo depende dos anteriores. O modelo de cada tipo usa chaves naturais (e-mail, sigla do curso, nome da turma + ano).',
  registered: (type: ImportType, n: number) =>
    count(
      n,
      types[type].feminine ? 'cadastrada' : 'cadastrado',
      types[type].feminine ? 'cadastradas' : 'cadastrados',
    ),
  ready: 'Pronto para importar',
  needsFirst: (type: ImportType) => `Importe ${types[type].short} antes`,
  calendarHint: 'Semestres, feriados, recessos e sábados letivos',
  legacyHint: 'Só Concluídas ou Canceladas',
  listError: 'Não foi possível conferir o que já existe. Tente de novo.',
  columnsTitle: 'Colunas do modelo',
  columnsHint: 'Use estes nomes exatos no cabeçalho do arquivo.',
  validUntilHelp:
    'Fim da validade (valid_until): em branco, a aula fica sem data de fim. Numa aula que já existe, deixar em branco apaga o fim que ela tinha.',
  legacyNote:
    'Único jeito de registrar datas passadas. Entram sem aceite, sem reservas de agenda, sem conflitos da época e sem notificações. Aceitam cadastros hoje inativos e guardam os nomes da época. O detalhe mostra "Registrado por: importação".',
  downloadTemplate: 'Baixar modelo CSV',
  templateError: 'Não foi possível baixar o modelo. Tente de novo.',
  pickFile: 'Escolher arquivo',
  changeFile: 'Trocar arquivo',
  fileMeta: (size: string) => `CSV · ${size}`,
  tooBig: 'O arquivo tem mais de 10 MB. Divida em partes menores e envie uma de cada vez.',
  offline: 'Sem conexão. O arquivo continua escolhido; envie quando a conexão voltar.',
  waitingConnection: 'Aguardando a conexão para enviar',
  rateLimited: (seconds: number) => `Muitos envios seguidos. Tente de novo em ${seconds} s.`,
  rateLimitedSoon: 'Muitos envios seguidos. Tente de novo em instantes.',
  uploadError: 'Não foi possível enviar o arquivo. Tente de novo.',
  continue: 'Continuar',
  validatingTitle: 'Validando…',
  validatingText:
    'O servidor confere cada linha: chaves, formatos e conflitos. Nada é gravado nesta etapa.',
  rows: (n: number) => count(n, 'linha', 'linhas'),
  newRows: (n: number) => count(n, 'nova', 'novas'),
  updateRows: (n: number) => count(n, 'atualização', 'atualizações'),
  unchangedRows: (n: number) => `${n} sem mudança`,
  errorRows: (n: number) => `${n} com erro`,
  previewLine: '#',
  showingFirst: (n: number) => `Mostrando as ${n} primeiras linhas.`,
  errorsTitle: (n: number) =>
    `${count(n, 'linha', 'linhas')} com erro. Nada será gravado até você corrigir e reenviar o arquivo.`,
  errorsHint: 'Reenviar não duplica: cada linha é atualizada pela chave natural.',
  onlyErrors: 'Só erros',
  allRows: 'Todas as linhas',
  line: (line: number) => `Linha ${line}`,
  lineColumn: (line: number, column: string) => `Linha ${line} · ${column}`,
  rowsError: 'Não foi possível carregar as linhas.',
  loadMore: 'Carregar mais',
  copyReport: 'Copiar relatório',
  reportCopied: 'Relatório copiado.',
  sendFixed: 'Enviar arquivo corrigido',
  sendAnother: 'Enviar outro arquivo',
  importButton: 'Importar',
  changedSince:
    'Nada foi gravado: os dados mudaram desde a validação. Corrija as linhas abaixo e envie o arquivo de novo.',
  confirmTitle: (type: ImportType, n: number) =>
    `Importar ${count(n, types[type].one, types[type].many)}?`,
  confirmText: (newRows: number, updateRows: number, unchanged: number) => {
    const parts = [
      newRows > 0 ? count(newRows, 'nova', 'novas') : null,
      updateRows > 0 ? count(updateRows, 'atualização', 'atualizações') : null,
    ].filter(Boolean);
    const kept =
      unchanged === 0
        ? ''
        : unchanged === 1
          ? ' A linha sem mudança fica como está.'
          : ` As ${unchanged} linhas sem mudança ficam como estão.`;
    return `${parts.join(' e ')}.${kept} Esta ação grava os dados.`;
  },
  back: 'Voltar',
  writingTitle: (type: ImportType, n: number) =>
    `Gravando ${count(n, types[type].one, types[type].many)}…`,
  writingText:
    'Não feche o app. Se a conexão cair, confirmar de novo continua de onde parou, sem duplicar.',
  progress: (done: number, total: number) => `${done} de ${total} linhas gravadas`,
  doneTitle: (type: ImportType, n: number) =>
    `${count(n, types[type].one, types[type].many)} ${
      types[type].feminine
        ? n === 1
          ? 'importada'
          : 'importadas'
        : n === 1
          ? 'importado'
          : 'importados'
    }`,
  doneText: (newRows: number, updated: number, unchanged: number) => {
    const parts = [
      newRows > 0 ? count(newRows, 'nova', 'novas') : null,
      updated > 0 ? count(updated, 'atualizada', 'atualizadas') : null,
      unchanged > 0 ? `${unchanged} sem mudança` : null,
    ].filter(Boolean) as string[];
    const last = parts.pop();
    return parts.length > 0 ? `${parts.join(', ')} e ${last}.` : `${last ?? ''}.`;
  },
  nextInOrder: (type: ImportType) => `Próximo na ordem: ${types[type].short}.`,
  view: (type: ImportType) => `Ver ${types[type].short.toLowerCase()}`,
  importNext: (type: ImportType) => `Importar ${types[type].short}`,
  failedTitle: 'Não foi possível concluir a importação.',
  failedNothing:
    'A conexão caiu durante a gravação. Nada foi gravado. Tente novamente: a confirmação não duplica.',
  failedUnknown: 'Não sabemos se a gravação terminou. Tente novamente: a confirmação não duplica.',
  partialTitle: 'A gravação parou no meio.',
  partialText: (type: ImportType, done: number, total: number) => {
    const female = types[type].feminine;
    const left = total - done;
    return `Confirmar de novo continua sem duplicar. Já ${done === 1 ? 'foi' : 'foram'} ${
      female ? (done === 1 ? 'gravada' : 'gravadas') : done === 1 ? 'gravado' : 'gravados'
    } ${done} de ${count(total, types[type].one, types[type].many)}; ${
      left === 1
        ? `${female ? 'a outra entra' : 'o outro entra'}`
        : `${female ? 'as outras' : 'os outros'} ${left} entram`
    } na próxima tentativa.`;
  },
  busyText:
    'A gravação continua no servidor. Se ela parar, você poderá confirmar de novo em até 5 minutos.',
  retry: 'Tentar novamente',
  importCsv: 'Importar CSV',
  hubTitle: 'Importação CSV',
  hubHint: 'Todas as entidades, tudo ou nada',
};
