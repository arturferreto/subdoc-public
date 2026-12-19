const lessons = (n: number) => (n === 1 ? '1 aula' : `${n} aulas`);
const periods = (n: number) => (n === 1 ? '1 período' : `${n} períodos`);
const days = (n: number) => (n === 1 ? '1 dia' : `${n} dias`);

export const leaveTexts = {
  title: 'Afastamento',
  choice: {
    title: 'O que você vai registrar?',
    lesson: 'Substituição de uma aula',
    lessonText: 'Um dia, com um ou mais períodos.',
    leave: 'Afastamento de vários dias',
    leaveText: 'Informe o período, de até 30 dias, e o app monta as suas aulas.',
    leaveTextOther: 'Informe a pessoa e o período, de até 30 dias, e o app monta as aulas.',
  },
  lessons,
  periods,
  close: 'Fechar',
  back: 'Voltar',
  continue: 'Continuar',
  retry: 'Tentar de novo',
  seeSubstitution: 'Ver substituição',

  periodTitleSelf: 'Quando você vai se afastar?',
  periodTitleOther: 'Quem vai se afastar, e quando?',
  teacherLabel: 'Professor',
  teacherPlaceholder: 'Escolha o professor',
  teacherSheet: 'Professor',
  teacherHelp: 'Você vai registrar em nome desta pessoa e escrever a justificativa.',
  noTeachers: 'Nenhum professor com aula na grade.',
  fromLabel: 'De',
  toLabel: 'Até',
  datePlaceholder: 'Escolha a data',
  rangeHelp: 'Até 30 dias. Feriados e recessos ficam de fora; sábados letivos entram.',
  tooLong: 'O afastamento pode ter até 30 dias. Para um período maior, registre em partes.',
  beforeStart: 'A data final precisa ser igual ou depois da inicial.',
  summarySelf: (n: number, dayCount: number) => `Você tem ${lessons(n)} em ${days(dayCount)}`,
  summaryOther: (name: string, n: number, dayCount: number) =>
    `${name} tem ${lessons(n)} em ${days(dayCount)}`,
  summaryRange: (range: string, periodCount: number) => `${range} · ${periods(periodCount)}`,
  dayRange: (first: string, last: string) => `${first} a ${last}`,
  skipped: (when: string, kind: string, description: string) =>
    `${when}: ${kind} (${description}). Fica de fora.`,
  closedKind: { HOLIDAY: 'feriado', RECESS: 'recesso' } as Record<string, string>,
  saturday: (when: string, weekday: string) =>
    `${when}: sábado letivo com a grade de ${weekday}. Entra.`,
  outside: (when: string, time: string) =>
    `${when}, ${time}: já tem uma substituição aberta. Fica de fora.`,
  loading: (from: string, to: string) => `Buscando as aulas de ${from} a ${to}…`,
  emptyTitleSelf: 'Nenhuma aula sua neste período',
  emptyTitleOther: (name: string) => `Nenhuma aula de ${name} neste período`,
  emptyText: 'Escolha outras datas.',
  errorTitle: 'Não foi possível buscar as aulas',
  errorText: 'Verifique a conexão e tente de novo. Nada foi registrado.',
  commitmentsSelf: (n: number) =>
    n === 1
      ? 'Você já vai substituir 1 aula neste período'
      : `Você já vai substituir ${n} aulas neste período`,
  commitmentsOther: (name: string, n: number) =>
    n === 1
      ? `${name} já vai substituir 1 aula neste período`
      : `${name} já vai substituir ${n} aulas neste período`,
  commitment: (line: string, owner: string) => `${line}, de ${owner}.`,
  commitmentsText: (n: number) =>
    n === 1
      ? 'O afastamento não muda essa substituição: se não for possível dar a aula, é preciso desistir dela.'
      : 'O afastamento não muda essas substituições: se não for possível dar as aulas, é preciso desistir delas.',

  justificationTitleSelf: 'Por que você vai se afastar?',
  justificationTitleOther: (name: string) => `Por que ${name} vai se afastar?`,
  justificationLabel: 'Justificativa (obrigatória)',
  justificationLabelOther: (name: string) => `Justificativa (escrita por você em nome de ${name})`,
  justificationHelp:
    'Uma só, para todas as aulas. Visível só para os envolvidos e para a Direção de Ensino.',
  justificationHelpOther: (name: string) =>
    `Uma só, para todas as aulas. Depois de salvar, só ${name} poderá alterá-la.`,
  declarationScope: (n: number) =>
    `Vale para todas as aulas do afastamento em aplicação de atividades (hoje, ${n === 1 ? '1 aula' : `as ${n}`}).`,

  reviewTitle: 'Quem vai substituir cada aula?',
  reviewText:
    'Todas começam em aplicação de atividades. Em cada aula, escolha o substituto, mude para troca ou deixe para definir depois.',
  laterAll: (n: number) => `Definir depois para todas (${n})`,
  laterRest: (n: number) =>
    n === 1 ? 'Definir depois para a que falta' : `Definir depois para as ${n} que faltam`,
  noLessonsDay: (when: string, kind: string, description: string) =>
    `${when}: ${kind} (${description}), sem aulas.`,
  saturdayDay: (weekday: string) => `Sábado letivo: grade de ${weekday}`,
  substitutePending: 'Substituto a escolher',
  choose: 'Escolher',
  change: 'Alterar',
  laterNote: 'A Direção de Ensino recebe um aviso.',
  swapLesson: (line: string) => `Aula da troca: ${line}`,
  outsideTag: 'Fora do afastamento',
  outsideText: (status: string, name: string | null) =>
    name
      ? `Já tem uma substituição aberta (${status}, com ${name}).`
      : `Já tem uma substituição aberta (${status}).`,
  missing: (n: number) => (n === 1 ? 'Falta decidir 1 aula.' : `Falta decidir ${n} aulas.`),
  allDecided: (n: number) =>
    n === 1 ? 'A aula tem uma decisão.' : `Todas as ${n} aulas têm uma decisão.`,

  lessonTitle: (when: string) => `Aula de ${when}`,
  modeTitle: 'Como esta aula será coberta?',
  swapNote:
    'Troca de aulas segue para a escolha do professor e da aula da troca, como na Nova substituição.',
  substituteTitle: 'Quem vai substituir?',
  laterTitle: 'Definir depois',
  laterText: 'Fica "Aguardando substituto", e a Direção de Ensino recebe um aviso.',
  useHere: 'Usar nesta aula',
  swapOutsideSelf: (from: string, to: string) =>
    `Aulas de ${from} a ${to} ficam de fora: é o período do seu afastamento.`,
  swapOutsideOther: (from: string, to: string) =>
    `Aulas de ${from} a ${to} ficam de fora: é o período do afastamento.`,
  swapInsideTitle: (name: string, className: string, until: string) =>
    `As aulas de ${name} no ${className} até ${until} caem dentro do afastamento`,
  swapInsideText:
    'A aula da troca precisa ficar fora do afastamento e em até 4 semanas desta aula. Escolha outro professor da turma ou mude esta aula para Aplicação de atividades, acima.',

  summaryTitle: 'Resumo do afastamento',
  periodSection: 'Período',
  datesRow: 'Datas',
  lessonsRow: 'Aulas',
  outsideRow: 'Ficam de fora',
  openOutside: 'já tem substituição',
  lessonsLine: (n: number, dayCount: number, periodCount: number) =>
    `${lessons(n)} em ${days(dayCount)} · ${periods(periodCount)}`,
  justificationSection: 'Justificativa',
  declarationLine: (n: number) =>
    `Declaração aceita · vale para ${n === 1 ? 'a 1 aula' : `as ${n} aulas`} em aplicação de atividades`,
  lessonsSection: 'Aulas e substitutos',
  personLine: (name: string, n: number, when: string) => `${name} · ${lessons(n)} (${when})`,
  swapLine: (name: string, n: number, when: string) =>
    `Troca com ${name} · ${lessons(n)} (${when})`,
  laterLine: (n: number, when: string) => `Definir depois · ${lessons(n)} (${when})`,
  noticeSection: 'Quem receberá aviso',
  noticePeople: (names: string, count: number) =>
    `${names} ${count > 1 ? 'receberão um aviso cada' : 'receberá um aviso'}, com as próprias aulas.`,
  noticeAdmin: (later: number) =>
    later === 0
      ? 'A Direção de Ensino receberá um aviso.'
      : later === 1
        ? 'A Direção de Ensino receberá um aviso da aula sem substituto.'
        : `A Direção de Ensino receberá um aviso das ${later} aulas sem substituto.`,
  registerCount: (n: number) =>
    n === 1 ? '1 aula será registrada.' : `${n} aulas serão registradas de uma vez.`,
  register: 'Registrar afastamento',
  networkHint:
    'Algumas aulas podem já ter sido registradas; ao tentar de novo, elas não se repetem.',

  created: (n: number, people: number) =>
    people === 0
      ? `Afastamento registrado (${lessons(n)}). A Direção de Ensino recebeu um aviso.`
      : `Afastamento registrado (${lessons(n)}). Avisos enviados a ${people === 1 ? '1 professor' : `${people} professores`} e à Direção de Ensino.`,
  resultTitle: (done: number, total: number) =>
    done === 0
      ? 'Nenhuma aula foi registrada'
      : `Afastamento registrado com ${done} de ${lessons(total)}`,
  droppedTitle: (n: number) =>
    n === 1 ? '1 aula entrou sem substituto' : `${n} aulas entraram sem substituto`,
  droppedLine: (lesson: string, reason: string) =>
    `${lesson}: ${reason} Indique outra pessoa quando puder.`,
  substituteNotFree: (name: string) => `${name} não está mais livre nesse horário.`,
  notEligible: (name: string) =>
    `${name} não pode receber a indicação: não tem aulas na grade ou o cadastro está inativo.`,
  convertedTitle: (n: number) =>
    n === 1
      ? '1 troca virou aplicação de atividades'
      : `${n} trocas viraram aplicação de atividades`,
  convertedBadge: 'Virou aplicação de atividades',
  convertedLine: (lesson: string, reason: string) =>
    `${lesson}: ${reason} A aula entrou em aplicação de atividades, sem substituto.`,
  swapFailed: (name: string) => `A troca com ${name} não foi possível.`,
  swapFailedBecause: (name: string, reason: string) =>
    `A troca com ${name} não foi possível: ${reason}`,
  defineSubstitute: 'Definir substituto',
  failedTitle: (n: number) => (n === 1 ? '1 aula não foi criada' : `${n} aulas não foram criadas`),
  failedLine: (lesson: string, reason: string) =>
    `${lesson}: ${reason} Se precisar, registre essa aula à parte.`,
  seeClassSubstitution: 'Ver a substituição da turma',
  resultRest: (n: number, notice: string) =>
    n === 1
      ? `A outra aula foi registrada como você escolheu. ${notice}`
      : `As outras ${n} aulas foram registradas como você escolheu. ${notice}`,
  notices: (people: number) =>
    people === 0
      ? 'A Direção de Ensino recebeu um aviso.'
      : `Avisos enviados a ${people === 1 ? '1 professor' : `${people} professores`} e à Direção de Ensino.`,
  understood: 'Entendi',
  reviewAgain: 'Revisar as aulas',

  detailTitle: (span: string) => `Afastamento de ${span}`,
  requesterLine: (name: string, isMe: boolean, n: number, dayCount: number) =>
    `${name}${isMe ? ' (você)' : ''} · ${lessons(n)} em ${days(dayCount)}`,
  modesLine: (activity: number, swap: number) =>
    activity > 0 && swap > 0
      ? `Aplicação de atividades em ${lessons(activity)} · troca de aulas em ${swap}`
      : activity > 0
        ? `Aplicação de atividades em ${lessons(activity)}`
        : `Troca de aulas em ${lessons(swap)}`,
  statusSection: 'Situação das aulas',
  pendingBanner: (n: number) =>
    n === 1 ? '1 aula ainda sem substituto.' : `${n} aulas ainda sem substituto.`,
  lessonsHeader: 'Aulas',
  volunteerBanner:
    'Quem confirmar primeiro assume a aula. Toque em Posso substituir nas aulas que quiser.',
  declarationCount: (who: string, n: number) => `${who} · ${lessons(n)} em aplicação de atividades`,
  loadErrorTitle: 'Não foi possível carregar o afastamento',
  loadErrorText: 'Verifique a conexão e tente de novo.',
  notFoundTitle: 'Afastamento não encontrado',
  notFoundText: 'Ele pode ter sido cancelado antes de ter aulas, ou o link está incorreto.',
  loadingDetail: 'Carregando o afastamento',

  askedTitle: (name: string, n: number) => `${name} pediu você em ${lessons(n)}`,
  askedLine: (span: string, dayList: string) => `Afastamento de ${span} · suas aulas: ${dayList}`,
  askedBanner: (name: string, waiting: number) =>
    waiting === 1
      ? `Responda para que ${name} saiba.`
      : `Responda para que ${name} saiba. Dá para aceitar todas de uma vez ou uma por uma.`,
  modeLine: (type: string, n: number) => `${type} · ${periods(n)}`,
  othersLine: (n: number) =>
    n === 1
      ? 'O afastamento tem mais 1 aula, com outra pessoa.'
      : `O afastamento tem mais ${n} aulas, com outras pessoas.`,
  acceptAll: (n: number) => `Aceitar todas (${n})`,
  acceptAllTitle: (n: number) => `Aceitar as ${n} aulas?`,
  acceptAllIntro: (name: string) => `Você vai substituir ${name} em:`,
  acceptAllNote:
    'Cada aula é conferida na hora. Se alguma não puder ser aceita, ela continua esperando a sua resposta.',
  acceptAllConfirm: 'Confirmar aceite',
  acceptedAll: (n: number, name: string) => `Você aceitou ${lessons(n)}. Aviso enviado a ${name}.`,
  acceptFailedTitle: 'Não foi possível aceitar esta aula',
  acceptChanged: 'A aula mudou depois que você abriu; confira e aceite de novo.',
  acceptHasClass: (subject: string, className: string, when: string) =>
    `Você tem aula de ${subject} (${className}) em ${when}.`,
  seeOther: 'Ver a outra substituição',

  partOf: (span: string) => `Parte do afastamento de ${span}`,
  partOfCount: (n: number) => `${lessons(n)} · ver todas e a situação de cada uma`,
  partOfAll: 'Ver todas as aulas e a situação de cada uma',

  cancelAction: 'Cancelar afastamento',
  cancelTitle: 'Cancelar o afastamento?',
  cancelOpen: (n: number, when: string) =>
    n === 1
      ? `A aula aberta, de ${when}, será cancelada.`
      : `As ${n} aulas abertas, de ${when}, serão canceladas.`,
  cancelDone: (n: number, dayList: string) =>
    n === 1
      ? `A aula de ${dayList} já foi concluída e fica como está.`
      : `As ${n} aulas de ${dayList} já foram concluídas e ficam como estão.`,
  cancelReasonLabel: 'Motivo do cancelamento (obrigatório)',
  cancelReasonHelp: (n: number) => (n === 1 ? null : `Um motivo só, para as ${n} aulas.`),
  cancelNoticeAdmins: 'a Direção de Ensino (pela aula sem substituto)',
  cancelNotice: (names: string, count: number) =>
    `${names} ${count > 1 ? 'receberão um aviso' : 'receberá um aviso'}.`,
  cancelled: (n: number) => `Afastamento cancelado (${lessons(n)}).`,
  cancelKeptTitle: (n: number) =>
    n === 1 ? '1 aula não foi cancelada' : `${n} aulas não foram canceladas`,
  seeLesson: 'Ver a aula',

  editJustification: 'Editar justificativa',
  editJustificationNote: 'A edição vale para as aulas abertas do afastamento.',
  editJustificationSave: 'Salvar',
  justificationSaved: (n: number) =>
    n === 1 ? 'Justificativa atualizada em 1 aula.' : `Justificativa atualizada em ${n} aulas.`,
  justificationNotSaved: (n: number) =>
    n === 1
      ? '1 aula não foi atualizada. Tente de novo.'
      : `${n} aulas não foram atualizadas. Tente de novo.`,

  historyOverline: 'Afastamento',
  historyTitle: (name: string, span: string) => `${name} · ${span}`,
  historyFiltered: (n: number, total: number) => `${n} de ${lessons(total)} neste filtro`,
  historyA11y: (name: string, spokenSpan: string) => `Afastamento de ${name}, ${spokenSpan}`,
  statusCount: {
    COMPLETED: (n: number) => (n === 1 ? '1 concluída' : `${n} concluídas`),
    CONFIRMED: (n: number) => (n === 1 ? '1 confirmada' : `${n} confirmadas`),
    WAITING_CONFIRMATION: (n: number) => `${n} aguardando confirmação`,
    PENDING_SUBSTITUTE: (n: number) => `${n} aguardando substituto`,
    CANCELLED: (n: number) => (n === 1 ? '1 cancelada' : `${n} canceladas`),
  },
} as const;
