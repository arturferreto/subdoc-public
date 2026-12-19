import type { Role, Shift, SubstitutionStatus, SubstitutionType } from '@/domain/enums';

import { importTexts } from './imports';
import { leaveTexts } from './leave';
import { termsOfUseTexts } from './terms-of-use';

export const statusLabel: Record<SubstitutionStatus, string> = {
  PENDING_SUBSTITUTE: 'Aguardando substituto',
  WAITING_CONFIRMATION: 'Aguardando confirmação',
  CONFIRMED: 'Confirmada',
  COMPLETED: 'Concluída',
  CANCELLED: 'Cancelada',
};

export const substitutionTypeLabel: Record<SubstitutionType, string> = {
  CLASS_SWAP: 'Troca de aulas',
  ACTIVITY_APPLICATION: 'Aplicação de atividades',
};

export const roleLabel: Record<Role, string> = {
  TEACHER: 'Professor(a)',
  ADMIN: 'Administrador(a)',
};

export const shiftLabel: Record<Shift, string> = {
  MORNING: 'Manhã',
  AFTERNOON: 'Tarde',
  EVENING: 'Noite',
};

export const ptBR = {
  imports: importTexts,
  leave: leaveTexts,
  termsOfUse: termsOfUseTexts,
  appName: 'Substituições Docentes',
  tabs: {
    week: 'Início',
    history: 'Histórico',
    notifications: 'Notificações',
    management: 'Gestão',
    profile: 'Perfil',
  },
  screens: {
    login: 'Entrar',
    accessDenied: 'Acesso negado',
    accessDisabled: 'Acesso desativado',
    week: 'Início',
    history: 'Histórico',
    notifications: 'Notificações',
    management: 'Gestão',
    profile: 'Perfil',
    substitutionDetail: 'Substituição',
    newSubstitution: 'Nova substituição',
    editSubstitution: 'Editar substituição',
    diagnostics: 'Diagnóstico',
  },
  placeholder: {
    comingSoon: 'Esta tela será implementada nas próximas etapas.',
  },
  states: {
    loading: 'Carregando…',
    errorTitle: 'Não foi possível carregar',
    retry: 'Tentar novamente',
    noPermissionTitle: 'Você não tem permissão para acessar esta área',
    noPermissionText: 'Esta função é exclusiva para administradores.',
    backToHome: 'Voltar ao início',
  },
  actions: {
    close: 'Fechar',
    openDiagnostics: 'Abrir diagnóstico',
  },
  offline: {
    banner: 'Sem conexão. Os dados podem estar desatualizados.',
    writeDisabled: 'Conecte-se à internet para continuar',
    title: 'Sem conexão com a internet',
    text: 'Confira sua conexão e tente de novo.',
  },
  auth: {
    checking: 'Verificando acesso…',
    checkFailedTitle: 'Não foi possível verificar seu acesso',
    checkFailedText: 'Confira sua conexão e tente de novo.',
    tagline: 'Registre ausências, encontre quem cubra a aula e acompanhe a semana do campus.',
    signInWithGoogle: 'Entrar com Google',
    institutionalHint: (domain: string) => `Use sua conta institucional @${domain}.`,
    institutionalHintGeneric: 'Use sua conta institucional.',
    version: (version: string) => `Versão ${version}`,
    signInErrors: {
      'google-failed': 'Não foi possível entrar com o Google. Tente novamente.',
      'play-services': 'Atualize o Google Play Services para entrar com o Google.',
      network: 'Sem conexão com o servidor. Confira a internet e tente novamente.',
      rejected: 'Não foi possível validar sua conta Google. Tente novamente.',
      unexpected: 'Não foi possível entrar agora. Tente novamente em instantes.',
    },
    emulator: {
      title: 'Entrar no emulador (desenvolvimento)',
      emailLabel: 'E-mail da conta de teste',
      submit: 'Entrar no emulador',
    },
    signedInAs: 'Você entrou como',
    useAnotherAccount: 'Usar outra conta',
    denied: {
      'student-domain': {
        title: 'Acesso exclusivo para servidores',
        text: 'Contas de estudante não têm acesso a este aplicativo.',
      },
      'other-domain': {
        title: 'Use sua conta institucional',
        text: 'Entre com um e-mail institucional.',
      },
      'not-authorized': {
        title: 'Seu acesso ainda não foi liberado',
        text: 'Procure a Direção de Ensino para solicitar seu cadastro.',
      },
      inactive: {
        title: 'Seu acesso está desativado',
        text: 'Procure a Direção de Ensino.',
      },
      'account-link-conflict': {
        title: 'Seu acesso precisa ser redefinido',
        text: 'Procure a Direção de Ensino.',
      },
    },
    otherDomainText: (domain: string) => `Entre com um e-mail @${domain}.`,
    notAuthorizedText: (campus: string) =>
      `Procure a Direção de Ensino do ${campus} para solicitar seu cadastro.`,
    inactiveText: (campus: string) => `Procure a Direção de Ensino do ${campus}.`,
    signedInAsLine: (email: string) => `Você entrou como ${email}`,
    offlineSignIn: 'Sem conexão. Conecte-se para entrar.',
    disabledTitle: 'Seu acesso foi desativado',
    disabledText:
      'Procure a Direção de Ensino. Seus dados locais e o token de notificações serão removidos ao sair.',
    signOut: 'Sair',
    updateTitle: 'Atualize o aplicativo para continuar',
    updateText: 'Esta versão não é mais compatível com o sistema. Baixe e instale a versão nova.',
    updateAction: 'Baixar atualização',
    updateUnavailable: 'Peça o link da versão nova à Direção de Ensino.',
    notificationTitle: 'Saiba na hora quando receber uma indicação',
    notificationText:
      'Avisamos por push quando alguém indicar você, aceitar, recusar ou alterar uma substituição.',
    notificationEnable: 'Ativar notificações',
    notificationLater: 'Agora não',
  },
  management: {
    administration: 'Administração',
    people: 'Pessoas',
    users: 'Usuários',
    usersHint: 'Quem pode entrar no app e com qual perfil',
    usersSummary: (active: number, inactive: number) =>
      `${active} ${active === 1 ? 'ativo' : 'ativos'} · ${inactive} ${inactive === 1 ? 'inativo' : 'inativos'}`,
    academicStructure: 'Estrutura acadêmica',
    courses: 'Cursos',
    coursesHint: 'Nome e sigla',
    coursesSummary: (n: number) => (n === 1 ? '1 curso' : `${n} cursos`),
    classes: 'Turmas e disciplinas ofertadas',
    classesHint: 'Curso, ano e semestre',
    classesSummary: (n: number) => (n === 1 ? '1 turma' : `${n} turmas`),
    subjects: 'Disciplinas',
    subjectsHint: 'Disciplinas que as turmas podem ofertar',
    subjectsSummary: (n: number) => (n === 1 ? '1 disciplina' : `${n} disciplinas`),
    schedule: 'Horários e calendário',
    timeSlots: 'Horários (períodos)',
    timeSlotsHint: 'Manhã, tarde e noite',
    timetable: 'Grade',
    timetableHint: 'Aulas de cada turma e professor, dia por dia',
    terms: 'Semestres',
    termsHint: 'Início e fim de cada semestre',
    calendar: 'Calendário acadêmico',
    calendarHint: 'Feriados, recessos e sábados letivos',
    pending: 'Pendências',
    pendingLoading: 'Carregando as pendências',
    withoutSubstitute: (n: number) =>
      n === 1 ? '1 substituição aguardando substituto' : `${n} substituições aguardando substituto`,
    withoutSubstituteHint: 'De hoje em diante',
    nextWithoutSubstitute: (day: string, time: string) => `A próxima é ${day} às ${time}`,
    overdue: (n: number) =>
      n === 1 ? '1 pendente com data passada' : `${n} pendentes com data passada`,
    overdueHint: 'Ainda abertas depois da aula',
    reviewRequired: (n: number) => `${n} com revisão necessária`,
    reviewRequiredHint: 'A grade ou o calendário mudou',
    termMissing: 'Semestre não configurado',
    termMissingHint: 'Cadastre as datas do semestre atual em Semestres.',
    summary: (semester: number | null) =>
      semester ? `Resumo do ${semester}º semestre` : 'Resumo do semestre',
    summaryCount: 'Substituições',
    summaryRequesters: 'Professores que solicitaram',
    ofActive: (n: number) => `de ${n} ativos`,
    openDashboard: 'Abrir dashboard',
    overviewError: 'Não foi possível carregar o resumo.',
    overviewRetry: 'Tentar de novo',
    data: 'Dados',
    export: 'Exportação CSV',
    exportHint: 'Escolha o período e os filtros',
  },
  dashboard: {
    title: 'Dashboard',
    export: 'Exportar CSV',
    period: 'Período',
    periods: {
      WEEK: 'Semana',
      MONTH: 'Mês',
      SEMESTER: 'Semestre',
      YEAR: 'Ano',
      CUSTOM: 'Outro',
    },
    previous: 'Período anterior',
    next: 'Próximo período',
    weekTitle: (start: string) => `Semana de ${start}`,
    semesterTitle: (semester: number, year: number) => `${semester}º semestre de ${year}`,
    semester: 'Semestre',
    inProgress: 'em andamento',
    days: (n: number) => (n === 1 ? '1 dia' : `${n} dias`),
    totalPeriod: 'Total no período',
    totalEver: 'Total desde o início',
    totalEverNote: 'inclui importadas',
    requesters: 'Professores que solicitaram',
    seeList: 'Ver lista',
    swaps: 'Trocas de aulas',
    swapsNote: 'cada troca conta 1',
    activities: 'Aplicação de atividades',
    shareOfPeriod: (percent: number) => `${percent}% do período`,
    requested: 'Solicitou',
    requestedNote: 'não conta canceladas',
    performed: 'Substituições que realizou',
    performedNote: 'só Concluídas',
    deltaPercent: (percent: number, previous: string) =>
      `${percent > 0 ? '+' : percent < 0 ? '\u2212' : ''}${Math.abs(percent)}% vs. ${previous}`,
    deltaCount: (n: number, previous: string) =>
      `${n > 0 ? '+' : n < 0 ? '\u2212' : ''}${Math.abs(n)} vs. ${previous}`,
    noPrevious: 'Sem registros no período anterior',
    previousWeek: 'semana anterior',
    previousRange: 'período anterior',
    previousSemester: 'semestre anterior',
    semesterShort: (semester: number) => `${semester}º semestre`,
    chartTitle: {
      DAY: 'Substituições por dia',
      WEEK: 'Substituições por semana',
      MONTH: 'Substituições por mês',
    },
    asTable: 'Ver como tabela',
    asChart: 'Ver como gráfico',
    tableBucket: { DAY: 'Dia', WEEK: 'Semana', MONTH: 'Mês' },
    tableCount: 'Substituições',
    bar: (label: string, n: number) =>
      `${label}: ${n === 1 ? '1 substituição' : `${n} substituições`}`,
    cancelledNote: 'Registros cancelados não são contabilizados.',
    partialWeeks: (month: string) => `Semanas que cruzam o mês contam só os dias de ${month}.`,
    futureMonths: (names: string, many: boolean) =>
      `${names} ainda ${many ? 'estão' : 'está'} por vir.`,
    futureWeeks: (n: number) =>
      n === 1
        ? 'A última semana ainda está por vir.'
        : `As últimas ${n} semanas ainda estão por vir.`,
    futureDays: (n: number) =>
      n === 1 ? 'O último dia ainda está por vir.' : `Os últimos ${n} dias ainda estão por vir.`,
    requestersTitle: (n: number) => `Professores que solicitaram · ${n}`,
    requesterCount: (n: number) =>
      n === 1 ? '1 substituição no período' : `${n} substituições no período`,
    customTitle: 'Período personalizado',
    customHelp:
      'Até 31 dias, o gráfico mostra dias; até 26 semanas, semanas; acima disso, meses. O período anterior tem o mesmo tamanho, logo antes.',
    cancel: 'Cancelar',
    apply: 'Aplicar',
    loading: 'Carregando o dashboard',
    emptyTitle: 'Nenhuma substituição neste período',
    emptyText: 'Escolha outro período ou tire os filtros.',
    errorTitle: 'Não foi possível carregar o dashboard',
    errorText: 'Verifique sua conexão e tente de novo.',
    offlineTitle: 'Sem conexão',
    offlineText: 'O dashboard precisa de internet. Tente de novo quando a conexão voltar.',
    retry: 'Tentar novamente',
    noTermTitle: 'Semestre não configurado',
    noTermText: 'Cadastre as datas do 1º e do 2º semestre em Semestres para ver este período.',
    noTermAction: 'Configurar semestres',
  },
  export: {
    title: 'Exportação CSV',
    includeCancelled: 'Incluir canceladas',
    count: (n: number) =>
      n === 1 ? '1 registro será exportado' : `${n} registros serão exportados`,
    none: '0 registros',
    noneText: 'Nada a exportar com esses filtros.',
    file: (name: string) => `Arquivo: ${name} (UTF-8)`,
    counting: 'Contando os registros…',
    countError: 'Não foi possível contar os registros.',
    privacy: 'O arquivo inclui justificativas. Compartilhe só com quem pode vê-las.',
    generate: 'Gerar CSV',
    generating: 'Gerando arquivo…',
    generated: (n: number) =>
      n === 1 ? 'Arquivo gerado: 1 registro.' : `Arquivo gerado: ${n} registros.`,
    error: 'Não foi possível gerar o arquivo.',
    retry: 'Tentar novamente',
    offline: 'Sem conexão. A contagem e o arquivo precisam de internet.',
    share: 'Compartilhar',
  },
  catalog: {
    add: 'Novo',
    activeLabel: 'Ativo',
    showInactive: 'Mostrar inativos',
    inactive: 'Inativo',
    filterLabel: 'Filtrar por nome',
    clearSearch: 'Limpar pesquisa',
    noResultsTitle: 'Nenhum resultado para a pesquisa',
    noResultsText: 'Confira o texto digitado ou mostre os inativos.',
    allInactiveTitle: 'Nenhum cadastro ativo',
    allInactiveText: 'Ative "Mostrar inativos" para ver os desativados.',
    save: 'Salvar',
    back: 'Voltar',
    close: 'Fechar',
    deactivateConfirm: 'Desativar',
    impactLoading: 'Verificando as substituições futuras…',
    impactError: 'Não foi possível verificar as substituições futuras. Tente de novo.',
    versionMismatch: 'Este registro foi alterado por outra pessoa. Recarregamos os dados.',
    networkError: 'Sem conexão com o servidor. Tente de novo.',
    openExisting: 'Abrir cadastro',
    toastSaved: 'Salvo.',
    flaggedText: (n: number) =>
      n === 1
        ? '1 substituição futura foi marcada como Revisão necessária. Aviso enviado aos envolvidos.'
        : `${n} substituições futuras foram marcadas como Revisão necessária. Aviso enviado aos envolvidos.`,
    viewSubstitutions: 'Ver substituições',
    notFoundTitle: 'Cadastro não encontrado',
    errors: {
      required: 'Preencha este campo.',
      tooLong: (max: number) => `Use até ${max} caracteres.`,
      invalid: 'Valor inválido.',
    },
  },
  courses: {
    title: 'Cursos',
    newTitle: 'Novo curso',
    editTitle: 'Editar curso',
    addLong: 'Novo curso',
    emptyTitle: 'Cadastre o primeiro curso',
    emptyText: 'Ou importe todos os cursos de uma vez por CSV.',
    nameLabel: 'Nome',
    acronymLabel: 'Sigla',
    summary: (acronym: string, activeClasses: number) =>
      `${acronym} · ${
        activeClasses === 0
          ? 'sem turmas ativas'
          : activeClasses === 1
            ? '1 turma'
            : `${activeClasses} turmas`
      }`,
    deactivate: 'Desativar curso',
    reactivate: 'Reativar curso',
    duplicateField: 'Essa sigla já está em uso.',
    duplicate: 'Já existe um curso com essa sigla.',
    duplicateOf: (name: string) =>
      `${name} já usa essa sigla. Use outra sigla ou edite o curso existente.`,
    duplicateOfInactive: (name: string) =>
      `${name} já usa essa sigla e está inativo. Use outra sigla ou reative o curso existente.`,
    toastCreated: (name: string) => `Curso ${name} cadastrado.`,
    toastDeactivated: (name: string) => `Curso ${name} desativado.`,
    toastReactivated: (name: string) => `Curso ${name} reativado.`,
    deactivateTitle: (name: string) => `Desativar ${name}?`,
    deactivateText:
      'Ele deixa de aparecer em novas substituições. Registros antigos continuam no histórico com o nome da época.',
    deactivateImpact: (n: number) =>
      n === 1
        ? '1 substituição futura usa este curso. Ela não será cancelada e receberá o selo Revisão necessária.'
        : `${n} substituições futuras usam este curso. Elas não serão canceladas e receberão o selo Revisão necessária.`,
    flaggedTitle: 'Curso desativado',
  },
  classes: {
    title: 'Turmas',
    newTitle: 'Nova turma',
    editTitle: 'Editar turma',
    addLong: 'Nova turma',
    emptyTitle: 'Cadastre a primeira turma',
    emptyText: 'Ou importe todas as turmas de uma vez por CSV. Importe os Cursos antes.',
    noCoursesText: 'Cadastre um curso antes de criar turmas.',
    openCourses: 'Abrir cursos',
    courseLabel: 'Curso',
    coursePlaceholder: 'Escolha o curso',
    courseLocked: 'O curso de uma turma não pode ser alterado.',
    courseInactive: 'Este curso está inativo. Escolha outro.',
    reactivateCourseFirst: 'O curso desta turma está inativo. Reative primeiro o curso.',
    noActiveCourses: 'Nenhum curso ativo',
    nameLabel: 'Nome',
    yearLabel: 'Ano',
    semesterLabel: 'Semestre (opcional)',
    semesterNone: '—',
    semesterNoneOption: 'Sem semestre (turma anual)',
    semester: (n: 1 | 2) => `${n}º semestre`,
    summary: (year: number, semester: 1 | 2 | null, offerings: number) =>
      [
        String(year),
        ...(semester ? [`${semester}º semestre`] : []),
        offerings === 0
          ? 'nenhuma disciplina ofertada'
          : offerings === 1
            ? '1 disciplina ofertada'
            : `${offerings} disciplinas ofertadas`,
      ].join(' · '),
    deactivate: 'Desativar turma',
    reactivate: 'Reativar turma',
    duplicateField: 'Este curso já tem uma turma com esse nome nesse ano.',
    duplicate: 'Já existe uma turma com esse nome nesse curso e ano.',
    duplicateOf: (name: string) =>
      `A turma ${name} já existe nesse curso e ano. Use outro nome ou edite a turma existente.`,
    duplicateOfInactive: (name: string) =>
      `A turma ${name} já existe nesse curso e ano e está inativa. Use outro nome ou reative a turma existente.`,
    toastCreated: (name: string) => `Turma ${name} cadastrada.`,
    toastDeactivated: (name: string) => `Turma ${name} desativada.`,
    toastReactivated: (name: string) => `Turma ${name} reativada.`,
    deactivateTitle: (name: string) => `Desativar ${name}?`,
    deactivateText:
      'Ela deixa de aparecer em novas substituições. Registros antigos continuam no histórico com o nome da época.',
    deactivateImpact: (n: number) =>
      n === 1
        ? '1 substituição futura usa esta turma. Ela não será cancelada e receberá o selo Revisão necessária.'
        : `${n} substituições futuras usam esta turma. Elas não serão canceladas e receberão o selo Revisão necessária.`,
    flaggedTitle: 'Turma desativada',
    errors: {
      yearInvalid: 'Informe o ano com 4 dígitos.',
      yearRange: 'Use um ano entre 2000 e 2100.',
    },
  },
  subjects: {
    title: 'Disciplinas',
    newTitle: 'Nova disciplina',
    editTitle: 'Editar disciplina',
    addLong: 'Nova disciplina',
    emptyTitle: 'Cadastre a primeira disciplina',
    emptyText: 'Ou importe todas as disciplinas de uma vez por CSV.',
    nameLabel: 'Nome',
    summary: (classes: number) =>
      classes === 0
        ? 'Sem ofertas'
        : classes === 1
          ? 'Ofertada em 1 turma'
          : `Ofertada em ${classes} turmas`,
    deactivate: 'Desativar disciplina',
    reactivate: 'Reativar disciplina',
    duplicateField: 'Esse nome já está em uso.',
    duplicate: 'Já existe uma disciplina com esse nome.',
    duplicateOf: (name: string) =>
      `A disciplina ${name} já existe. Use outro nome ou edite a disciplina existente.`,
    duplicateOfInactive: (name: string) =>
      `A disciplina ${name} já existe e está inativa. Use outro nome ou reative a disciplina existente.`,
    toastCreated: (name: string) => `Disciplina ${name} cadastrada.`,
    toastDeactivated: (name: string) => `Disciplina ${name} desativada.`,
    toastReactivated: (name: string) => `Disciplina ${name} reativada.`,
    deactivateTitle: (name: string) => `Desativar ${name}?`,
    deactivateText:
      'Ela deixa de aparecer em novas substituições. Registros antigos continuam no histórico com o nome da época.',
    deactivateImpact: (n: number) =>
      n === 1
        ? '1 substituição futura usa esta disciplina. Ela não será cancelada e receberá o selo Revisão necessária.'
        : `${n} substituições futuras usam esta disciplina. Elas não serão canceladas e receberão o selo Revisão necessária.`,
    flaggedTitle: 'Disciplina desativada',
  },
  users: {
    title: 'Usuários',
    searchLabel: 'Pesquisar por nome ou e-mail',
    showInactive: 'Mostrar inativos',
    add: 'Novo usuário',
    active: 'Ativo',
    inactive: 'Inativo',
    neverSignedIn: 'Ainda não acessou',
    emptyTitle: 'Nenhum usuário cadastrado',
    emptyText: 'Cadastre quem pode entrar no app.',
    noResultsTitle: 'Nenhum resultado para a pesquisa',
    noResultsText: 'Confira o nome ou o e-mail digitado.',
    clearSearch: 'Limpar pesquisa',
    count: (n: number) => (n === 1 ? '1 usuário' : `${n} usuários`),
    newTitle: 'Novo usuário',
    editTitle: 'Editar usuário',
    notFoundTitle: 'Usuário não encontrado',
    nameLabel: 'Nome',
    emailLabel: 'E-mail institucional',
    emailHelpCreate: 'Confira o e-mail: ele não poderá ser alterado depois.',
    emailLocked:
      'O e-mail não pode ser alterado. Para corrigir, desative este cadastro e crie outro.',
    roleLabel: 'Perfil',
    activeLabel: 'Ativo',
    lastAdmin:
      'É preciso ter pelo menos um administrador ativo. A opção Professor(a) e o switch Ativo estão bloqueados.',
    accessLabel: 'Acesso',
    accessLinked: 'Conta Google vinculada',
    accessWaiting: 'Aguardando o próximo login',
    accessLastLogin: (when: string) => `Último acesso: ${when}.`,
    accessHelp: 'Use se a pessoa não consegue entrar porque a conta Google dela foi recriada.',
    deactivateUser: 'Desativar usuário',
    reactivateUser: 'Reativar usuário',
    networkError: 'Sem conexão com o servidor. Tente de novo.',
    save: 'Salvar',
    errors: {
      name: {
        required: 'Informe o nome.',
        'too-long': 'Use até 120 caracteres.',
      },
      email: {
        required: 'Informe o e-mail.',
        invalid: 'Informe um e-mail válido.',
        'too-long': 'O e-mail é longo demais.',
        student: 'E-mails de estudante não podem ser autorizados',
        'other-domain': 'Use um e-mail institucional.',
      },
      emailOtherDomain: (domain: string) => `Use um e-mail @${domain}.`,
    },
    duplicate: 'Este e-mail já está cadastrado',
    openExisting: 'Abrir cadastro',
    versionMismatch: 'Este registro foi alterado por outra pessoa. Recarregamos os dados.',
    makeAdminTitle: (name: string) => `Tornar ${name} administrador(a)?`,
    makeAdminText: 'Passará a gerenciar cadastros e as substituições de todos.',
    makeAdminConfirm: 'Tornar Administrador(a)',
    makeTeacherTitle: (name: string) => `Tornar ${name} professor(a)?`,
    makeTeacherText: 'Perderá as permissões de administrador.',
    makeTeacherConfirm: 'Tornar Professor(a)',
    deactivateTitle: (name: string) => `Desativar ${name}?`,
    deactivateLoss: (name: string) => `${name} perderá o acesso imediatamente.`,
    deactivateRequesterOpen: (n: number, name: string) =>
      n === 1
        ? `1 substituição futura em que ${name} é solicitante será cancelada.`
        : `${n} substituições futuras em que ${name} é solicitante serão canceladas.`,
    deactivateKept: (n: number) =>
      n === 1 ? '1 já começou e será mantida.' : `${n} já começaram e serão mantidas.`,
    deactivateSubstituteOpen: (n: number, name: string) =>
      n === 1
        ? `Em 1, ${name} sai da substituição, e ela volta para Aguardando substituto.`
        : `Em ${n}, ${name} sai da substituição, e elas voltam para Aguardando substituto.`,
    deactivateNotice: 'Os envolvidos e a Direção de Ensino receberão um aviso.',
    deactivateDependents: (n: number, name: string) =>
      n === 1
        ? `1 substituição de outro professor dependia de uma troca com ${name} e será marcada para revisão.`
        : `${n} substituições de outros professores dependiam de uma troca com ${name} e serão marcadas para revisão.`,
    deactivateConfirm: 'Desativar',
    deactivateImpactError: 'Não foi possível carregar o impacto. Tente de novo.',
    reactivateConfirm: 'Reativar',
    resetAccess: 'Redefinir acesso',
    resetTitle: (name: string) => `Redefinir o acesso de ${name}?`,
    resetText:
      'Sai do app em todos os aparelhos. No próximo login, a conta Google usada passa a ser a vinculada.',
    back: 'Voltar',
    toastCreated: (name: string) => `${name} pode entrar com a conta Google institucional.`,
    toastSaved: 'Salvo',
    toastDeactivated: (name: string, updated: number) =>
      `Acesso de ${name} desativado.${
        updated === 0
          ? ''
          : updated === 1
            ? ' 1 substituição atualizada. Aviso enviado aos envolvidos.'
            : ` ${updated} substituições atualizadas. Aviso enviado aos envolvidos.`
      }`,
    toastReactivated: (name: string) => `${name} foi reativado(a).`,
    toastReset: 'Acesso redefinido',
    toastResetFailed: 'Não foi possível redefinir o acesso',
  },
  offerings: {
    sectionTitle: (n: number) => `Disciplinas ofertadas · ${n}`,
    add: 'Adicionar disciplina',
    active: 'Ativa',
    inactive: 'Inativa · registros antigos mantidos',
    subjectInactive: 'Disciplina inativa · reative a disciplina antes',
    classInactive: 'Turma inativa: reative a turma para ofertar disciplinas.',
    emptyText: 'Nenhuma disciplina ofertada nesta turma.',
    saveFirst: 'Depois de salvar a turma, abra-a de novo para ofertar as disciplinas.',
    sheetTitle: (className: string) => `Adicionar disciplina à turma ${className}`,
    sheetEmpty: 'Todas as disciplinas ativas já são ofertadas nesta turma.',
    confirm: (n: number) =>
      n === 0
        ? 'Adicionar disciplinas'
        : n === 1
          ? 'Adicionar 1 disciplina'
          : `Adicionar ${n} disciplinas`,
    toastAdded: (n: number) =>
      n === 1 ? '1 disciplina adicionada.' : `${n} disciplinas adicionadas.`,
    toastAddFailed: (n: number) =>
      n === 1
        ? 'Não foi possível adicionar 1 disciplina. Tente de novo.'
        : `Não foi possível adicionar ${n} disciplinas. Tente de novo.`,
    toastReactivated: (subject: string) => `${subject} voltou a ser ofertada.`,
    toastDeactivated: (subject: string) => `${subject} deixou de ser ofertada.`,
    toastFailed: 'Não foi possível alterar a oferta. Tente de novo.',
    inactiveReference: 'Reative primeiro a turma e a disciplina desta oferta.',
    versionMismatch: 'Esta oferta foi alterada por outra pessoa. Recarregamos os dados.',
    deactivateTitle: (subject: string, className: string) =>
      `Desativar ${subject} na turma ${className}?`,
    deactivateText:
      'Ela deixa de aparecer em novas substituições desta turma. Registros antigos continuam no histórico com o nome da época.',
    deactivateImpact: (n: number) =>
      n === 1
        ? '1 substituição futura usa esta oferta. Ela não será cancelada e receberá o selo Revisão necessária.'
        : `${n} substituições futuras usam esta oferta. Elas não serão canceladas e receberão o selo Revisão necessária.`,
    flaggedTitle: 'Oferta desativada',
  },
  push: {
    offText: 'Notificações desativadas. Você não recebe os avisos de indicação.',
    enable: 'Ativar',
    openSettings: 'Abrir ajustes do sistema',
    dismiss: 'Dispensar aviso',
    item: 'Notificações',
    itemOn: 'Avisos por push',
    itemOff: 'Desativadas nos ajustes do aparelho',
    now: 'agora',
    openHint: 'Abre a substituição',
    dismissBanner: 'Fechar o aviso',
  },
  notifications: {
    markAll: 'Marcar todas como lidas',
    markAllError: 'Não foi possível marcar as notificações como lidas. Tente de novo.',
    loading: 'Carregando as notificações',
    errorTitle: 'Não foi possível carregar as notificações',
    offline: 'Sem conexão. As notificações podem estar desatualizadas.',
    emptyTitle: 'Você não tem notificações',
    emptyText: 'Avisamos aqui quando alguém indicar você ou mudar uma substituição sua.',
    footer:
      'Notificações com mais de 12 meses são apagadas. O histórico da substituição continua no detalhe.',
    unread: 'Não lida',
    minutesAgo: (n: number) => `há ${n} min`,
    hoursAgo: (n: number) => `há ${n} h`,
    yesterday: 'ontem',
    tabUnread: (n: number) =>
      n === 1
        ? 'Notificações, 1 não lida'
        : n > 99
          ? 'Notificações, mais de 99 não lidas'
          : `Notificações, ${n} não lidas`,
  },
  filters: {
    title: 'Filtros',
    weekTitle: 'Filtros da semana',
    teacher: 'Professor',
    allTeachers: 'Todos os professores',
    searchTeacher: 'Buscar professor',
    course: 'Curso',
    allCourses: 'Todos os cursos',
    class: 'Turma',
    allClasses: 'Todas as turmas',
    subject: 'Disciplina',
    allSubjects: 'Todas as disciplinas',
    pickCourseFirst: 'Escolha um curso primeiro',
    loading: 'Carregando…',
    status: 'Status',
    statusWeek: 'Status (múltipla escolha)',
    cancelledOut: 'Canceladas não aparecem na semana; use o Histórico.',
    type: 'Modalidade',
    reviewOnly: 'Só com revisão necessária',
    reviewOnlyText: 'A grade mudou depois do registro',
    overdueOnly: 'Pendentes com data passada',
    overdueOnlyText: 'Aguardando substituto ou confirmação, com a data já passada',
    clear: 'Limpar',
    apply: 'Aplicar',
    noOptions: 'Nenhuma opção',
    optionsError: 'Não foi possível carregar as opções dos filtros.',
    inactive: (name: string) => `${name} (cadastro inativo)`,
    inactiveSuffix: ' (cadastro inativo)',
    range: 'Intervalo de datas',
    thisWeek: 'Esta semana',
    thisMonth: 'Este mês',
    thisSemester: 'Este semestre',
    last30: 'Últimos 30 dias',
    custom: 'Personalizado',
    from: 'De',
    to: 'Até',
    datePlaceholder: 'dd/mm/aaaa',
    rangeError: 'A data final vem antes da inicial.',
    rangeBoth: (from: string, to: string) => `${from} – ${to}`,
    rangeFrom: (from: string) => `${from} em diante`,
    rangeTo: (to: string) => `até ${to}`,
  },
  history: {
    title: 'Histórico',
    export: 'Exportar CSV',
    loading: 'Carregando o histórico',
    loadingMore: 'Carregando mais…',
    moreError: 'Não foi possível carregar mais.',
    retryMore: 'Tentar carregar mais',
    loadMore: 'Carregar mais',
    emptyPeriodTitle: 'Nenhum registro no período',
    emptyPeriodText: (range: string) =>
      `Não há substituições ${range}. Escolha outro intervalo em Filtros.`,
    emptyEverText: 'Ainda não há substituições registradas.',
    rangeBoth: (from: string, to: string) => `de ${from} a ${to}`,
    rangeFrom: (from: string) => `a partir de ${from}`,
    rangeTo: (to: string) => `até ${to}`,
    changePeriod: 'Mudar o período',
    filteredTitle: 'Nenhum resultado para os filtros',
    filteredText: 'Nenhuma substituição combina com os filtros escolhidos.',
    clearFilters: 'Limpar filtros',
    refreshError: 'Não foi possível atualizar o histórico. Tente de novo.',
    errorTitle: 'Não foi possível carregar o histórico',
    errorText: 'Verifique sua conexão e tente de novo.',
    offlineTitle: 'Sem conexão',
    offlineText: 'O Histórico precisa de internet. Tente de novo quando a conexão voltar.',
    retry: 'Tentar novamente',
  },
  calendarSheet: {
    title: 'Escolha a data',
    close: 'Fechar',
    confirm: 'Confirmar data',
    previousMonth: 'Mês anterior',
    nextMonth: 'Próximo mês',
    unavailable: 'indisponível',
    weekdays: ['S', 'T', 'Q', 'Q', 'S', 'S', 'D'],
    placeholder: 'Escolha a data',
  },
  timeSlots: {
    title: 'Horários',
    newTitle: 'Novo horário',
    editTitle: 'Editar horário',
    addLong: 'Novo horário',
    emptyTitle: 'Cadastre o primeiro horário',
    emptyText: 'Ou importe todos os horários de uma vez por CSV.',
    nameLabel: 'Nome',
    shiftLabel: 'Turno',
    startLabel: 'Início',
    endLabel: 'Fim',
    orderLabel: 'Ordem',
    timePlaceholder: '07:30',
    summary: (start: string, end: string, order: number) => `${start}–${end} · ordem ${order}`,
    deactivate: 'Desativar horário',
    reactivate: 'Reativar horário',
    duplicateField: 'Este turno já tem um horário com esse início e esse fim.',
    duplicate: 'Já existe um horário neste turno com esse início e esse fim.',
    duplicateOf: (name: string) =>
      `${name} já usa esse turno, esse início e esse fim. Mude o horário ou edite o existente.`,
    duplicateOfInactive: (name: string) =>
      `${name} já usa esse turno, esse início e esse fim e está inativo. Reative o existente.`,
    toastCreated: (name: string) => `Horário ${name} cadastrado.`,
    toastDeactivated: (name: string) => `Horário ${name} desativado.`,
    toastReactivated: (name: string) => `Horário ${name} reativado.`,
    toastReplaced:
      'O horário estava em uso: criamos uma versão nova e desativamos a anterior, que continua no histórico.',
    deactivateTitle: (name: string) => `Desativar ${name}?`,
    deactivateText:
      'Ele deixa de aparecer na grade e em novas substituições. Registros antigos continuam no histórico.',
    deactivateImpact: (n: number) =>
      n === 1
        ? '1 substituição futura usa este horário. Ela não será cancelada e receberá o selo Revisão necessária.'
        : `${n} substituições futuras usam este horário. Elas não serão canceladas e receberão o selo Revisão necessária.`,
    flaggedTitle: 'Horário desativado',
    timesInUseHint:
      'Se este horário já estiver na grade, mudar o início ou o fim cria uma versão nova e desativa esta.',
    errors: {
      time: 'Use o formato 07:30.',
      notBeforeEnd: 'O início precisa ser antes do fim.',
      order: 'Use um número a partir de 1.',
    },
  },
  terms: {
    title: 'Semestres',
    newYear: 'Novo ano',
    previousYear: 'Ano anterior',
    nextYear: 'Próximo ano',
    semester: (n: 1 | 2) => `${n}º semestre`,
    formTitle: (n: 1 | 2, year: number) => `${n}º semestre de ${year}`,
    notConfigured: 'Não configurado',
    range: (start: string, end: string) => `${start} – ${end}`,
    emptyTitle: (year: number) => `Nenhum semestre cadastrado para ${year}`,
    emptyText: 'O dashboard usa estas datas para o período Semestre.',
    addFirst: 'Cadastrar 1º semestre',
    startLabel: 'Início',
    endLabel: 'Fim',
    toastSaved: 'Salvo.',
    overlap: 'O 1º semestre precisa terminar antes de o 2º começar.',
    overlapFirstEnds: (date: string) =>
      `O 1º semestre precisa terminar antes de o 2º começar (o 1º termina em ${date}).`,
    overlapSecondStarts: (date: string) =>
      `O 1º semestre precisa terminar antes de o 2º começar (o 2º começa em ${date}).`,
    afterPrevious: (semester: 1 | 2, year: number, date: string) =>
      `Precisa começar depois do fim do ${semester}º semestre de ${year} (${date}).`,
    beforeNext: (semester: 1 | 2, year: number, date: string) =>
      `Precisa terminar antes do início do ${semester}º semestre de ${year} (${date}).`,
    conflict: 'As datas se sobrepõem a outro semestre. Confira as datas dos semestres vizinhos.',
    errors: {
      endBeforeStart: 'O fim precisa ser depois do início.',
      endInvalid: (year: number) =>
        `O fim precisa ser no mesmo dia ou depois do início, e no máximo em ${year + 1}.`,
      startOutOfYear: (year: number) => `O início precisa ser em ${year}.`,
      endOutOfYear: (year: number) => `O fim pode ir no máximo até ${year + 1}.`,
    },
  },
  calendar: {
    title: (year: number) => `Calendário ${year}`,
    listTitle: 'Calendário acadêmico',
    add: 'Adicionar data',
    newTitle: 'Nova data',
    editTitle: 'Editar data',
    filters: {
      ALL: 'Todos',
      HOLIDAY: 'Feriados',
      RECESS: 'Recessos',
      SCHOOL_SATURDAY: 'Sábados letivos',
    },
    type: { HOLIDAY: 'Feriado', RECESS: 'Recesso', SCHOOL_SATURDAY: 'Sábado letivo' },
    typeLabel: 'Tipo',
    typeLocked: 'O tipo não pode ser alterado. Para trocar, desative esta data e crie outra.',
    dateLabel: 'Data',
    startLabel: 'Início',
    endLabel: 'Fim',
    descriptionLabel: 'Descrição',
    followsLabel: 'Segue a grade de',
    follows: (weekday: string) => `Segue a grade de ${weekday}`,
    weekdaysShort: {
      MONDAY: 'Seg',
      TUESDAY: 'Ter',
      WEDNESDAY: 'Qua',
      THURSDAY: 'Qui',
      FRIDAY: 'Sex',
    },
    weekdaysLong: {
      MONDAY: 'segunda',
      TUESDAY: 'terça',
      WEDNESDAY: 'quarta',
      THURSDAY: 'quinta',
      FRIDAY: 'sexta',
    },
    saturdaysOnly: 'Só sábados.',
    onlySaturdaysReason: 'só sábados',
    saturdayTaken: (description: string) => `já é sábado letivo: ${description}`,
    legendStruck: 'Riscados: só sábados.',
    legendLine: (day: string, type: string, description: string) =>
      `${day} ${type.toLowerCase()}: ${description}`,
    holidayReason: (type: string, description: string) => `${type}: ${description}`,
    emptyTitle: (year: number) => `Nenhum feriado, recesso ou sábado letivo em ${year}`,
    emptyText: 'Cadastre as datas que mudam as aulas do ano.',
    noResultsTitle: 'Nenhuma data deste tipo',
    toastSaved: 'Data salva.',
    toastCreated: () => 'Data salva.',
    toastDeactivated: () => 'Data desativada.',
    toastReactivated: () => 'Data reativada.',
    deactivate: 'Desativar data',
    reactivate: 'Reativar data',
    deactivateTitle: (name: string) => `Desativar ${name}?`,
    deactivateText: 'A data deixa de valer para o cadastro de substituições e para os lembretes.',
    deactivateImpact: () => '',
    flaggedTitle: 'Data salva',
    conflict:
      'Já existe um feriado, um recesso ou um sábado letivo nesta data. Confira o calendário.',
    duplicateField: 'Já existe uma data igual.',
    duplicate: 'Já existe uma data igual.',
    duplicateOf: () => 'Já existe uma data igual.',
    duplicateOfInactive: () => 'Já existe uma data igual.',
    errors: {
      outOfYear: (year: number) => `Escolha uma data de ${year}.`,
      endBeforeStart: 'O fim precisa ser no mesmo dia ou depois do início.',
      notSaturday: 'Escolha um sábado.',
      endTooFar: 'O fim pode ir no máximo até o ano seguinte ao do início.',
      descriptionTooLong: 'Use até 120 caracteres.',
    },
  },
  timetable: {
    title: 'Grade',
    add: 'Aula na grade',
    addLong: 'Nova aula na grade',
    newTitle: 'Nova aula na grade',
    editTitle: 'Editar aula',
    byLabel: 'Ver a grade',
    by: { class: 'Por turma', teacher: 'Por professor' },
    classLabel: 'Turma',
    classPlaceholder: 'Escolha a turma',
    teacherLabel: 'Professor',
    teacherPlaceholder: 'Escolha o professor',
    noTeachers: 'Nenhum professor ativo',
    courseLabel: 'Curso',
    coursePlaceholder: 'Escolha o curso',
    pickCourseFirst: 'Escolha o curso antes',
    noClasses: 'Nenhuma turma ativa neste curso',
    subjectLabel: 'Disciplina',
    subjectPlaceholder: 'Escolha a disciplina',
    pickClassFirst: 'Escolha a turma antes',
    noOfferings: 'Nenhuma disciplina ofertada nesta turma',
    weekdayLabel: 'Dia da semana',
    weekdayPlaceholder: 'Escolha o dia',
    slotLabel: 'Período',
    slotPlaceholder: 'Escolha o período',
    noSlots: 'Nenhum período ativo',
    validFromLabel: 'Válido a partir de',
    validUntilLabel: 'Válido até',
    validHelp: 'Deixe em branco para valer sem limite de data.',
    clearDate: 'Limpar',
    editLocked: 'Só a vigência pode mudar. Para trocar o resto, desative esta aula e crie outra.',
    pickClassTitle: 'Escolha uma turma',
    pickClassText: 'Veja a grade da turma, dia por dia.',
    pickTeacherTitle: 'Escolha um professor',
    pickTeacherText: 'Veja as aulas do professor, dia por dia.',
    emptyClassTitle: 'Esta turma não tem grade cadastrada',
    emptyTeacherTitle: (name: string | null) =>
      name ? `${name} não tem aulas na grade` : 'Esta pessoa não tem aulas na grade',
    emptyText: 'Cadastre as aulas para que as substituições usem a grade.',
    noneTitle: 'A grade está vazia',
    noneText:
      'Adicione as aulas ou importe a grade por CSV. Importe Usuários, Ofertas e Horários antes.',
    weekdayTitle: {
      MONDAY: 'Segunda-feira',
      TUESDAY: 'Terça-feira',
      WEDNESDAY: 'Quarta-feira',
      THURSDAY: 'Quinta-feira',
      FRIDAY: 'Sexta-feira',
      SATURDAY: 'Sábado',
      SUNDAY: 'Domingo',
    },
    weekdayHeader: {
      MONDAY: 'Segunda',
      TUESDAY: 'Terça',
      WEDNESDAY: 'Quarta',
      THURSDAY: 'Quinta',
      FRIDAY: 'Sexta',
      SATURDAY: 'Sábado',
      SUNDAY: 'Domingo',
    },
    weekdayPlural: {
      MONDAY: 'às segundas',
      TUESDAY: 'às terças',
      WEDNESDAY: 'às quartas',
      THURSDAY: 'às quintas',
      FRIDAY: 'às sextas',
      SATURDAY: 'aos sábados',
      SUNDAY: 'aos domingos',
    },
    rowTitle: (order: string, start: string, end: string, subject: string) =>
      `${order} · ${start}–${end} · ${subject}`,
    validRange: (from: string, until: string) => `de ${from} até ${until}`,
    validFrom: (from: string) => `a partir de ${from}`,
    validUntil: (until: string) => `até ${until}`,
    when: (weekday: string, slot: string, start: string, end: string) =>
      `${weekday}, ${slot} (${start}–${end})`,
    teacherConflict: (teacher: string, subject: string, className: string, when: string) =>
      `${teacher} já tem aula de ${subject} na turma ${className} ${when}.`,
    classConflict: (className: string, subject: string, teacher: string, when: string) =>
      `A turma ${className} já tem ${subject} com ${teacher} ${when}.`,
    teacherRule: 'Um professor não pode estar em dois lugares no mesmo horário.',
    classRule: 'Uma turma não pode ter dois professores no mesmo horário.',
    pickAnother: 'Escolha outro período ou outro dia.',
    inactiveReference:
      'Um cadastro desta aula ficou inativo: a pessoa, a oferta ou o período. Escolha de novo.',
    reactivateInactiveReference:
      'Reative primeiro o cadastro da pessoa, a oferta e o período desta aula.',
    lessonName: 'a aula',
    errors: { untilBeforeFrom: 'O fim precisa ser no mesmo dia ou depois do início.' },
    toastSaved: 'Grade salva.',
    toastCreated: () => 'Grade salva.',
    toastDeactivated: () => 'Aula desativada.',
    toastReactivated: () => 'Aula reativada.',
    deactivate: 'Desativar aula',
    reactivate: 'Reativar aula',
    deactivateTitle: () => 'Desativar esta aula da grade?',
    deactivateText: 'A aula deixa de valer na grade. Registros antigos continuam no histórico.',
    deactivateImpact: (n: number) =>
      n === 1
        ? '1 substituição futura usa esta aula.'
        : `${n} substituições futuras usam esta aula.`,
    flaggedTitle: 'Grade salva',
    duplicateField: 'Já existe uma aula igual.',
    duplicate: 'Já existe uma aula igual.',
  },
  week: {
    title: 'Substituições',
    previousWeek: 'Semana anterior',
    nextWeek: 'Próxima semana',
    currentWeek: 'Semana atual',
    currentWeekLabel: 'Voltar para a semana atual',
    awaiting: (count: number) =>
      count === 1
        ? '1 substituição aguarda sua resposta'
        : `${count} substituições aguardam sua resposta`,
    answerNow: 'Responder agora',
    toReview: (count: number) =>
      count === 1
        ? '1 substituição precisa de revisão: a grade mudou'
        : `${count} substituições precisam de revisão: a grade mudou`,
    reviewNow: 'Revisar',
    overdue: 'Data passada',
    scope: 'Mostrar',
    all: 'Todas',
    mine: 'Minhas',
    filters: (count: number) => (count > 0 ? `Filtros (${count})` : 'Filtros'),
    removeFilter: (label: string) => `Remover filtro: ${label}`,
    filteredTitle: 'Nenhum resultado para os filtros',
    filteredText: 'Nenhuma substituição desta semana combina com os filtros escolhidos.',
    clearFilters: 'Limpar filtros',
    pickDateHint: 'Abre o calendário para ir à semana de outra data',
    today: 'Hoje',
    emptyTitle: 'Nenhuma substituição nesta semana',
    emptyText: 'Quando houver substituições, elas aparecem aqui.',
    noSubstitute: 'Substituto não definido',
    swapLesson: 'Aula da troca',
    swapCardLabel: (
      requester: string,
      substitute: string,
      day: string,
      time: string,
      status: string,
      awaitingYou: boolean,
    ) =>
      `Aula da troca de ${requester} com ${substitute}, ${day}, ${time}, ${status}${awaitingYou ? ', aguarda sua resposta' : ''}. Toque duas vezes para ver detalhes.`,
    to: 'para',
    extraPeriods: (count: number) => `+${count} períodos`,
    dayHeader: (weekday: string, day: string) => `${weekday.toUpperCase()} · ${day}`,
    weekdayNames: ['domingo', 'segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado'],
    note: (day: string, type: string, description: string) => `${day}: ${type} · ${description}`,
    noteSaturday: (day: string, weekday: string) =>
      `${day}: Sábado letivo · segue a grade de ${weekday}`,
    cardLabel: (
      requester: string,
      substitute: string | null,
      day: string,
      time: string,
      status: string,
      awaitingYou: boolean,
    ) =>
      `Substituição de ${requester} para ${substitute ?? 'substituto não definido'}, ${day}, ${time}, ${status}${awaitingYou ? ', aguarda sua resposta' : ''}. Toque duas vezes para ver detalhes.`,
  },
  newSubstitution: {
    stepOf: (step: number) => `Passo ${step} de 4`,
    close: 'Fechar',
    continue: 'Continuar',
    back: 'Voltar',
    lessonTitleSelf: 'Qual aula você vai deixar?',
    lessonTitleOther: 'Qual aula será coberta?',
    requesterSelf: (name: string) => `Solicitante: você (${name})`,
    requesterLabel: 'Solicitante',
    requesterPlaceholder: 'Escolha o professor',
    requesterSheet: 'Em nome de quem?',
    requesterHelp: 'Você vai registrar em nome desta pessoa e escrever a justificativa.',
    requesterHelpNamed: (name: string) =>
      `Você vai registrar em nome de ${name} e escrever a justificativa. ${name} receberá um aviso.`,
    noRequesters: 'Nenhum professor com aula na grade',
    courseLabel: 'Curso',
    coursePlaceholder: 'Escolha o curso',
    classLabel: 'Turma',
    classPlaceholder: 'Escolha a turma',
    pickCourseFirst: 'Escolha o curso primeiro',
    subjectLabel: 'Disciplina',
    subjectPlaceholder: 'Escolha a disciplina',
    subjectHelpSelf: 'Mostramos só as disciplinas da sua grade.',
    subjectHelpOther: 'Mostramos só as disciplinas da grade do solicitante.',
    noOptions: 'Nenhuma opção na grade',
    dateLabel: 'Data',
    today: 'Hoje',
    tomorrow: 'Amanhã',
    daysSelf: (subject: string, className: string, days: string) =>
      `Suas aulas de ${subject} na turma ${className}: ${days}.`,
    daysOther: (subject: string, name: string, className: string, days: string) =>
      `Aulas de ${subject} de ${name} na turma ${className}: ${days}.`,
    noLessonSelf: (subject: string, className: string, onDay: string, days: string) =>
      `Você não dá aula de ${subject} na turma ${className} ${onDay}. Suas aulas dessa disciplina: ${days}.`,
    noLessonOther: (
      name: string,
      subject: string,
      className: string,
      onDay: string,
      days: string,
    ) =>
      `${name} não dá aula de ${subject} na turma ${className} ${onDay}. Aulas dessa disciplina: ${days}.`,
    pastDate: 'A data não pode ser anterior a hoje.',
    closedDate: (day: string, type: string, description: string) =>
      `${day} é ${type} (${description}). Não há aula nessa data.`,
    dayPast: 'antes de hoje',
    dayClosed: (type: string, description: string) => `${type}: ${description}`,
    legendClosed: (day: string, type: string, description: string) =>
      `${day} ${type}: ${description}`,
    legendSaturday: (day: string, weekday: string) => `${day} sábado letivo (grade de ${weekday})`,
    closedType: { HOLIDAY: 'feriado', RECESS: 'recesso' },
    weekdayNames: ['domingo', 'segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado'],
    and: 'e',
    periodsLabel: 'Períodos',
    periodsHintSelf: (subject: string, className: string) =>
      `Só os períodos em que você dá ${subject} na turma ${className} nesse dia. Aceita não consecutivos.`,
    periodsHintOther: (name: string, subject: string, className: string) =>
      `Só os períodos em que ${name} dá ${subject} na turma ${className} nesse dia. Aceita não consecutivos.`,
    periodsPick: 'Escolha a disciplina e a data para ver os períodos.',
    periodsError: 'Não foi possível carregar os períodos.',
    slotChip: (name: string, start: string, end: string) => `${name} · ${start}–${end}`,
    noScheduleSelfTitle: 'Você ainda não tem aulas na grade',
    noScheduleSelfText: 'Procure a Direção de Ensino.',
    noScheduleOther: (name: string) => `${name} não tem aulas na grade nas próximas 4 semanas`,
    modeTitle: 'Como a aula será coberta?',
    activityText: 'Outro professor aplica as atividades que você deixa preparadas.',
    swapText: 'Você troca aulas com outra pessoa que dá aula nesta turma; as duas acontecem.',
    swapTeacherTitle: 'Com quem você vai trocar?',
    swapTeacherHelp: (className: string) =>
      `Só professores que dão aula no ${className}. A troca precisa de um professor (não há "definir depois").`,
    swapNoTeachersTitle: (className: string) => `Nenhum outro professor dá aula no ${className}`,
    swapNoTeachersText: 'Volte e escolha Aplicação de atividades.',
    swapLessonTitle: (name: string) => `Qual aula de ${name} você vai dar?`,
    swapLessonRange: (name: string, className: string, from: string, to: string) =>
      `Aulas de ${name} no ${className} · ${from} a ${to} (4 semanas)`,
    swapLessonMeta: (subject: string, periods: string, sameDay: boolean) =>
      `${subject} · ${periods}${sameDay ? ' · mesmo dia, sem sobreposição' : ''}`,
    swapSlotsTitle: 'Períodos da troca',
    swapTooMany: (count: number) =>
      `Escolha até ${count === 1 ? '1 período' : `${count} períodos`}: sua aula tem ${count}.`,
    swapTooManyHelp: 'O lado da troca pode ter a mesma quantidade de períodos ou menos.',
    swapCalendarNote:
      'Feriados e recessos não oferecem aulas; o sábado letivo oferece as aulas do dia que ele segue.',
    swapNoLessonsTitle: (name: string, className: string, from: string) =>
      `${name} não tem aulas no ${className} nas 4 semanas a partir de ${from}`,
    swapNoLessonsText:
      'Escolha outro professor da turma ou volte e escolha Aplicação de atividades.',
    swapLessonsError: 'Não foi possível carregar as aulas.',
    swapOtherTeacher: 'Escolher outro professor',
    swapOtherLesson: 'Escolher outra aula',
    swapSidePrefix: 'Na aula da troca:',
    swapSummaryTitle: 'Confira a troca',
    swapChangeLesson: 'Alterar aula da troca',
    swapSection: 'Troca',
    swapDifferentClass: 'A aula da troca precisa ser da mesma turma.',
    swapTooManySlots: (count: number) =>
      `Escolha no máximo ${count === 1 ? '1 período' : `${count} períodos`} na aula da troca.`,
    swapBeforeOriginal: 'A aula da troca não pode ser antes da sua aula.',
    swapOverlapsOriginal: 'No mesmo dia, a aula da troca não pode coincidir com a sua.',
    swapNotInSchedule: (name: string) => `Esta aula não está na grade de ${name} nessa data.`,
    swapTooFar: 'A aula da troca precisa estar em até 4 semanas.',
    declarationAccepted: 'Declaração aceita',
    declarationTitle: 'Declaração de aplicação de atividades',
    declarationText:
      'Declaro estar ciente de que devo fornecer ao docente responsável pela substituição e à coordenação do curso todo o material necessário para aplicação das atividades em tempo hábil.',
    declarationOnBehalf: (name: string) =>
      `Você está declarando como responsável por este registro em nome de ${name}.`,
    declarationAccept: 'Entendi e estou ciente',
    substituteTitle: 'Quem vai substituir?',
    substituteHelp:
      'Primeiro, as pessoas livres no horário. As ocupadas aparecem desabilitadas, com o motivo. O servidor confere de novo ao salvar.',
    candidatesError: 'Não foi possível carregar os professores.',
    candidatesEmpty: 'Nenhum professor disponível para indicar.',
    candidateBusyRegular: (subject: string, className: string, time: string) =>
      `Tem aula de ${subject} no ${className} às ${time}`,
    candidateBusySubstitution: (time: string) => `Já substitui outra aula às ${time}`,
    candidateBusy: 'Indisponível neste horário',
    candidatesLabel: 'Professores',
    conflictHint: 'Não existe "continuar mesmo assim": altere os períodos ou a data.',
    conflictAction: 'Alterar períodos',
    conflictOpen: 'Ver registro',
    checking: 'Conferindo a agenda…',
    checkError: 'Não foi possível conferir a agenda.',
    conflictSlot: (label: string) => `${label}, em conflito`,
    later: 'Definir depois',
    laterText: 'Fica "Aguardando substituto", e a Direção de Ensino recebe um aviso.',
    reviewTitle: 'Justificativa e revisão',
    justificationLabel: 'Justificativa (obrigatória)',
    justificationLabelOther: (name: string) =>
      `Justificativa (escrita por você em nome de ${name})`,
    justificationHelp: 'Visível só para os envolvidos e para a Direção de Ensino.',
    justificationHelpOther: (name: string) => `Depois de salvar, só ${name} poderá alterá-la.`,
    justificationRequired: 'Escreva a justificativa.',
    justificationTooLong: 'Use até 255 caracteres.',
    counter: (count: number) => `${count}/255`,
    change: 'Alterar',
    lessonSection: 'Aula',
    requesterRow: 'Solicitante',
    registeredBy: (name: string, by: string) => `${name} · registrado por ${by}`,
    classRow: 'Turma',
    dateRow: 'Data',
    modeSection: 'Modalidade e substituto',
    modeRow: 'Modalidade',
    declaredSelf: 'Aplicação de atividades · declaração aceita ✓',
    declaredOther: 'Aplicação de atividades · declaração feita por você',
    substituteRow: 'Substituto',
    submit: 'Registrar substituição',
    created: (substitute: string | null) =>
      substitute
        ? `Substituição registrada. Aviso enviado a ${substitute}.`
        : 'Substituição registrada. Aviso enviado à Direção de Ensino.',
    discardTitle: 'Descartar rascunho?',
    discardText: 'O que você preencheu será perdido.',
    discardConfirm: 'Descartar',
    discardCancel: 'Continuar editando',
    problemTitle: 'Não foi possível registrar',
    nothingSaved: 'Nada foi salvo.',
    fixLesson: 'Altere a data ou os períodos.',
    goToLesson: 'Alterar a aula',
    goToMode: 'Alterar a modalidade',
    goToSubstitute: 'Escolher outro professor',
    pickAnotherSubstitute: 'Escolha outro professor.',
    goToJustification: 'Revisar a justificativa',
    tryAgain: 'Tentar de novo',
    networkError: 'Sem conexão com o servidor.',
    when: (day: string, start: string, end: string) => `${day}, das ${start} às ${end}`,
    requesterBusySelf: (when: string) => `Você já está em outra substituição em ${when}.`,
    requesterBusyOther: (name: string, when: string) =>
      `${name} já está em outra substituição em ${when}.`,
    classBusy: (className: string, when: string) =>
      `A turma ${className} já tem uma substituição em ${when}.`,
    duplicate: (name: string, className: string, day: string, start: string, end: string) =>
      `Já existe um registro para ${name}, ${className}, ${day}, ${start}–${end}.`,
    notInScheduleSelf:
      'Esta aula não está na sua grade nesse dia. A grade pode ter mudado; escolha de novo.',
    notInScheduleOther: (name: string) =>
      `Esta aula não está na grade de ${name} nesse dia. A grade pode ter mudado; escolha de novo.`,
    requesterInactive: (name: string) =>
      `${name} tem o cadastro inativo e não pode ter substituições abertas.`,
    requesterInactiveSelf: 'Seu cadastro está inativo e não pode ter substituições abertas.',
    requesterIsSubstitute: 'O solicitante não pode ser o próprio substituto.',
    substituteBusy: (name: string, when: string) => `${name} já tem outra substituição em ${when}.`,
    substituteHasClass: (name: string, subject: string, className: string, when: string) =>
      `${name} tem aula de ${subject} (${className}) em ${when}.`,
    openExisting: 'Abrir registro',
    nonSchoolDay: (day: string) => `${day} não é dia letivo. Não há aula nessa data.`,
  },
  editSubstitution: {
    title: 'Revise e altere o que precisar',
    requesterLocked:
      'O solicitante não pode ser alterado. Para outro professor, cancele e registre uma nova substituição.',
    reconfirmInfo: (name: string) =>
      `Mudanças de data, horário, turma ou disciplina fazem ${name} precisar confirmar de novo.`,
    justificationLabel: 'Justificativa',
    justificationOwnerOnly: 'Somente o solicitante pode alterar a justificativa.',
    justificationCompleted: 'A justificativa não pode ser alterada depois de concluída.',
    save: 'Salvar alterações',
    saved: (substitute: string | null, removed: string | null) =>
      substitute && removed
        ? `Alterações salvas. Aviso enviado a ${substitute} e a ${removed}.`
        : substitute
          ? `Alterações salvas. Aviso enviado a ${substitute}.`
          : removed
            ? `Alterações salvas. Aviso enviado a ${removed} e à Direção de Ensino.`
            : 'Alterações salvas.',
    laterText: 'Fica "Aguardando substituto".',
    completedInfo: (name: string) =>
      `Esta substituição já foi concluída. Mudanças de data, horário, turma, disciplina ou substituto fazem ${name} precisar confirmar de novo.`,
    pastDate: 'A data atual pode ficar. Se mudar, escolha hoje ou depois.',
    substituteTitle: 'Substituto',
    removes: (name: string) => `Remove ${name} sem indicar outro`,
    swapTitle: 'Trocar o substituto?',
    swapText: (from: string, to: string) =>
      `${from} sairá da substituição e receberá um aviso. ${to} receberá a solicitação e precisará aceitar.`,
    swapConfirm: 'Trocar e salvar',
    removeTitle: (name: string) => `Remover ${name}?`,
    removeText: (name: string) =>
      `${name} sairá da substituição e receberá um aviso. O registro volta para Aguardando substituto, e a Direção de Ensino também recebe um aviso.`,
    removeConfirm: 'Remover e salvar',
    lockedOne: (teacher: string, day: string) =>
      `A substituição com ${teacher} em ${day} depende desta troca. Só a justificativa pode ser alterada agora.`,
    lockedMany: (count: number) =>
      `${count} substituições dependem desta troca. Só a justificativa pode ser alterada agora.`,
    lockedField: (name: string, day: string) =>
      `Travado enquanto existir a substituição com ${name} em ${day}`,
    lockedFieldMany: 'Travado enquanto existirem as substituições dependentes',
    lockedDiscarded: 'O que você tinha alterado, fora a justificativa, foi descartado.',
    see: 'Ver',
    swapReconfirmInfo: (name: string) =>
      `Mudanças de data, horário, turma, disciplina, modalidade ou troca fazem ${name} precisar confirmar de novo.`,
    swapCard: 'Modalidade e troca',
    swapLessonRow: 'Aula da troca',
    swapLessonValue: (day: string, times: string, subject: string) =>
      `${day} · ${times} · ${subject}`,
    swapToActivity: (name: string, day: string) =>
      `${name} continua na substituição e precisará aceitar de novo. A aula de ${day} deixa de fazer parte da troca.`,
    removeSwapRow: 'Remover a troca',
    removeSwapRowText: (name: string) => `${name} deixa de dar a sua aula, sem outra troca`,
    swapTeacherTitle: 'Trocar o professor da troca?',
    swapTeacherText: (from: string, day: string, to: string) =>
      `${from} deixará de dar a sua aula e receberá um aviso. A aula de ${day} deixa de fazer parte da troca. ${to} receberá a nova troca e precisará aceitar.`,
    removeSwapTitle: (name: string) => `Remover a troca com ${name}?`,
    removeSwapText: (name: string, day: string) =>
      `${name} deixará de dar a sua aula e receberá um aviso. A aula de ${day} deixa de fazer parte da troca. O registro volta para Aguardando substituto, e a Direção de Ensino também recebe um aviso.`,
    reconfirmTitle: (name: string) => `${name} precisará confirmar de novo`,
    reconfirmText: 'O status voltará para Aguardando confirmação até a nova confirmação.',
    reconfirmCompletedText:
      'Ao salvar uma alteração relevante numa Concluída, ela volta para Aguardando confirmação. A data atual continua aceita; mudá-la só permite hoje em diante.',
    declarationTitle: 'Confirme a declaração de novo',
    noLongerEditable: 'Esta substituição já foi concluída e não pode mais ser editada.',
    notEditableTitle: 'Esta substituição não pode mais ser editada',
    justificationError: 'Não foi possível carregar a justificativa.',
  },
  review: {
    badge: 'Revisão necessária',
    revise: 'Revisar',
    strip: (reason: string | null) =>
      reason
        ? `A grade mudou: ${reason}. Revise esta substituição.`
        : 'A grade mudou. Revise esta substituição.',
    swapStrip: (reason: string | null) =>
      reason
        ? `A grade mudou. Na aula da troca: ${reason}. Revise esta substituição.`
        : 'A grade mudou. Revise esta substituição.',
    swapNotInSchedule: (subject: string, day: string, name: string | null) =>
      `${subject} de ${day} não está mais na ${name ? `grade de ${name}` : 'sua grade'}`,
    dependencyLost: 'a troca da qual esta substituição dependia foi desfeita',
    participantDeactivated: (day: string) =>
      `Uma das pessoas desta troca teve o cadastro desativado. A aula de ${day} precisa ser revista pela Direção de Ensino.`,
    hasClass: (name: string | null) => `${name ?? 'você'} agora tem aula neste horário`,
    inSubstitution: (name: string | null) =>
      `${name ?? 'você'} agora está em outra substituição neste horário`,
    classBusy: (className: string) =>
      `a turma ${className} agora tem outra substituição neste horário`,
    duplicate: 'agora existe outro registro para esta aula',
    notInSchedule: (name: string | null) =>
      name ? `esta aula não está mais na grade de ${name}` : 'esta aula não está mais na sua grade',
    nonSchoolDay: (day: string) => `${day} não é mais dia letivo no calendário`,
    inactive: 'um cadastro desta aula foi desativado',
  },
  detail: {
    noSubstitute: 'Substituto não definido',
    to: 'para',
    notDefined: 'Não definido',
    you: (name: string) => `${name} (você)`,
    pendingBanner: 'Ainda sem substituto. Aviso enviado à Direção de Ensino.',
    setSubstitute: 'Definir substituto',
    pickSubstitute: 'Indicar substituto',
    pick: (name: string) => `Indicar ${name}`,
    substituteSet: (name: string) => `Substituto definido. Aviso enviado a ${name}.`,
    designated: (requester: string) =>
      `Você recebeu esta indicação. Responda para que ${requester} saiba.`,
    designatedPast: 'Esta aula já aconteceu. Você ainda pode responder.',
    declinedStrip: (name: string) => `${name} recusou. Escolha outro substituto.`,
    withdrewStrip: (name: string) => `${name} desistiu. Escolha outro substituto.`,
    dependencyOne: (teacher: string, day: string, times: string) =>
      `A substituição com ${teacher} em ${day}, ${times} depende desta troca. Enquanto ela existir, esta troca não pode ser cancelada, desfeita nem editada, exceto a justificativa.`,
    dependencyMany: (count: number) =>
      `${count} substituições dependem desta troca. Enquanto elas existirem, esta troca não pode ser cancelada, desfeita nem editada, exceto a justificativa.`,
    seeSubstitution: 'Ver substituição',
    seeSubstitutions: 'Ver substituições',
    blockedTitle: {
      cancel: 'Não é possível cancelar esta troca agora',
      withdraw: 'Não é possível desistir agora',
      decline: 'Não é possível recusar agora',
    },
    blockedOne:
      'A substituição abaixo depende desta troca. Resolva aquela substituição primeiro; depois esta troca volta a poder ser cancelada ou editada.',
    blockedMany:
      'As substituições abaixo dependem desta troca. Resolva essas substituições primeiro; depois esta troca volta a poder ser cancelada ou editada.',
    andMore: (count: number) => `e mais ${count}`,
    dependentsTitle: 'Substituições que dependem desta troca',
    dependentsText:
      'Abra cada uma para resolver. Quando todas forem resolvidas, esta troca volta a poder ser cancelada ou editada.',
    dependentWhen: (day: string, times: string, className: string) =>
      `${day} · ${times} · ${className}`,
    blockedLabel: (action: string) => `${action}, bloqueado: depende de outra substituição`,
    dependentYou: 'Você',
    swapDeclinedStrip: (name: string) =>
      `${name} recusou a troca. Escolha outra pessoa e outra aula.`,
    swapWithdrewStrip: (name: string) =>
      `${name} desistiu da troca. Escolha outra pessoa e outra aula.`,
    chooseSwap: 'Escolher troca',
    accept: 'Aceitar',
    decline: 'Recusar',
    acceptTitle: 'Confirmar aceite',
    acceptSwapTitle: 'Confirmar a troca?',
    declineSwapTitle: 'Recusar esta troca?',
    declineSwapConfirm: 'Recusar troca',
    declineSwapInfo: (day: string, requester: string) =>
      `Sua aula de ${day} deixa de fazer parte da troca. ${requester} e a Direção de Ensino verão o motivo, e o registro volta para Aguardando substituto.`,
    declineSwapInfoFor: (name: string, day: string, requester: string) =>
      `A aula de ${name} (${day}) deixa de fazer parte da troca. ${requester} e ${name} verão o motivo, e o registro volta para Aguardando substituto.`,
    withdrawSwapTitle: 'Desistir desta troca?',
    withdrawSwapInfo: (requester: string, day: string, times: string, swapDay: string) =>
      `Você deixará de dar a aula de ${requester} em ${day}, ${times}. Sua aula de ${swapDay} deixa de fazer parte da troca, e o registro volta para Aguardando substituto. ${requester} e a Direção de Ensino verão o motivo.`,
    keepSwap: 'Manter troca',
    withdrawSwap: 'Desistir da troca',
    acceptSelf: (subject: string, className: string, day: string, start: string, end: string) =>
      `Você vai dar ${subject} para o ${className} ${day}, das ${start} às ${end}.`,
    acceptOther: (
      name: string,
      subject: string,
      className: string,
      day: string,
      start: string,
      end: string,
    ) => `${name} vai dar ${subject} para o ${className} ${day}, das ${start} às ${end}.`,
    acceptPastSelf: (day: string) =>
      `Esta aula já aconteceu em ${day}. Aceite para registrar que você deu a aula.`,
    acceptPastOther: (name: string, day: string) =>
      `Esta aula já aconteceu em ${day}. Aceite para registrar que ${name} deu a aula.`,
    acceptConfirm: 'Confirmar aceite',
    accepted: (requester: string) => `Você confirmou. Aviso enviado a ${requester}.`,
    acceptedFor: (name: string) => `Aceite registrado em nome de ${name}.`,
    acceptConflictSelf:
      'Não foi possível aceitar: você agora tem aula ou outra substituição neste horário.',
    acceptConflictOther: (name: string) =>
      `Não foi possível aceitar: ${name} agora tem aula ou outra substituição neste horário.`,
    volunteer: 'Posso substituir',
    volunteerStrip: 'Esta aula está sem substituto. Quem confirmar primeiro assume a aula.',
    volunteerTitle: 'Assumir esta aula?',
    volunteerInfo: (requester: string) =>
      `Ao confirmar, você assume a aula e ela passa para Confirmada. ${requester} e a Direção de Ensino receberão um aviso.`,
    volunteerSummary: 'Resumo da aula',
    volunteerTime: 'Horário',
    volunteerType: 'Modalidade',
    volunteerRequester: 'Quem pediu',
    volunteerConfirm: 'Confirmar e assumir a aula',
    volunteered: (requester: string) => `Você assumiu a aula. Aviso enviado a ${requester}.`,
    volunteerTaken: 'Outra pessoa já assumiu esta aula. Atualizamos os dados.',
    volunteerChanged: 'Esta aula mudou. Atualizamos os dados.',
    volunteerConflictTitle: 'Não foi possível assumir a aula',
    volunteerConflict: (when: string) =>
      when
        ? `Você agora tem aula ou outra substituição neste horário (${when}).`
        : 'Você agora tem aula ou outra substituição neste horário.',
    volunteerNotEligibleTitle: 'Você não pode assumir esta aula',
    volunteerNotEligible:
      'Seu cadastro não permite assumir substituições. Procure a Direção de Ensino.',
    volunteerStarted: 'Esta aula já começou.',
    declineTitle: 'Recusar esta substituição?',
    declineTitleFor: (name: string) => `Recusar em nome de ${name}`,
    declineInfo: (requester: string) =>
      `${requester} e a Direção de Ensino verão o motivo. O registro volta para Aguardando substituto.`,
    declineInfoFor: (requester: string, name: string) =>
      `${requester} e ${name} verão o motivo. O registro volta para Aguardando substituto.`,
    declineReason: 'Motivo da recusa',
    declineConfirm: 'Recusar substituição',
    declined: (requester: string) => `Recusa registrada. Aviso enviado a ${requester}.`,
    declinedFor: (name: string) => `Recusa registrada em nome de ${name}.`,
    respondFor: (name: string) => `Responder por ${name}`,
    respondTitle: (name: string) => `Responder em nome de ${name}`,
    respondText: (name: string) =>
      `Use quando ${name} avisou por outro meio. ${name} receberá um aviso de que você respondeu.`,
    acceptFor: 'Aceitar em nome',
    declineFor: 'Recusar em nome',
    withdraw: 'Desistir da substituição',
    withdrawTitle: 'Desistir desta substituição?',
    withdrawInfo: (requester: string, day: string, times: string) =>
      `Você deixará de substituir em ${day}, ${times}. ${requester} e a Direção de Ensino receberão um aviso, e o registro volta para Aguardando substituto.`,
    withdrawReason: 'Motivo da desistência',
    withdrawn: (requester: string) =>
      `Você desistiu da substituição. Aviso enviado a ${requester} e à Direção de Ensino.`,
    lateTitle: 'Não é mais possível desistir',
    lateText: (day: string, start: string) =>
      `A aula já começou (${day}, ${start}). A desistência só vale até o início do 1º período.`,
    confirmedBy: 'Aceite registrado por',
    releaseSection: 'Última recusa ou desistência',
    released: (who: string, kind: 'DECLINED' | 'WITHDRAWN', day: string, reason: string) =>
      `${who} ${kind === 'DECLINED' ? 'recusou' : 'desistiu'} em ${day}: «${reason}»`,
    releasedSelf: (kind: 'DECLINED' | 'WITHDRAWN', day: string, reason: string) =>
      `Você ${kind === 'DECLINED' ? 'recusou' : 'desistiu'} em ${day}: «${reason}»`,
    declinedByAdmin: (admin: string, name: string, day: string, reason: string) =>
      `Recusa registrada por ${admin} em nome de ${name} em ${day}: «${reason}»`,
    releaseNote: (requester: boolean, kind: 'DECLINED' | 'WITHDRAWN') =>
      `Visível para ${requester ? 'você' : 'o solicitante'}, a Direção de Ensino e quem ${kind === 'DECLINED' ? 'recusou' : 'desistiu'}. Some quando um novo substituto é indicado.`,
    lessonSection: 'Aula',
    course: 'Curso',
    class: 'Turma',
    subject: 'Disciplina',
    date: 'Data',
    periods: 'Períodos',
    slotLine: (name: string, shift: string, start: string, end: string) =>
      `${name} · ${shift} · ${start}–${end}`,
    peopleSection: 'Pessoas',
    requester: 'Solicitante',
    substitute: 'Substituto',
    swapTeacher: 'Professor(a) da troca',
    swapSection: 'Troca',
    swapTimes: 'Horários',
    swapSummary: 'Quem dá o quê, quando',
    swapYourLesson: 'Na sua aula',
    swapLessonOf: (name: string) => `Na aula de ${name}`,
    swapBlockTitle: (whose: string, day: string, times: string | null, count: string) =>
      times ? `${whose} · ${day}, ${times} · ${count}` : `${whose} · ${day} · ${count}`,
    swapPeriods: (count: number) => (count === 1 ? '1 período' : `${count} períodos`),
    swapPeriodsOf: (count: number, total: number) => `${count} de ${total} períodos`,
    swapCovers: (count: number, total: number) => `a troca cobre ${count} dos ${total} períodos`,
    swapYouGive: (subject: string) => `Você dá ${subject}`,
    swapGives: (name: string, subject: string) => `${name} dá ${subject}`,
    swapForClass: (className: string) => ` para o ${className}`,
    registeredBy: 'Registrado por',
    declarationSection: 'Declaração',
    declaredByYou: 'Declaração de ciência aceita por você',
    declaredBy: (name: string) => `Declaração de ciência aceita por ${name}`,
    declaredOnBehalf: (name: string) => `Declaração feita por ${name}`,
    justificationSection: 'Justificativa',
    restricted: 'Justificativa visível só para os envolvidos e para a Direção de Ensino.',
    justificationError: 'Não foi possível carregar a justificativa.',
    cancellationSection: 'Cancelamento',
    reason: 'Motivo',
    cancelledBy: 'Cancelado por',
    importedRecord: 'Registro importado',
    cancelledAt: 'Cancelado em',
    cancelledAutomatically: 'Cancelada automaticamente',
    requesterDeactivated: 'Solicitante com o cadastro desativado',
    reopensIfActive: 'Só reabre se o cadastro de quem pediu voltar a ficar ativo.',
    recordSection: 'Registro',
    createdAt: 'Criado em',
    updatedAt: 'Última alteração',
    completedAuto: (when: string) => `${when} · concluída automaticamente`,
    reopenedBy: 'Reaberta por',
    reopened: (name: string, when: string) => `${name} em ${when}`,
    edit: 'Editar',
    editJustification: 'Editar justificativa',
    cancel: 'Cancelar substituição',
    keep: 'Manter substituição',
    cancelTitle: 'Cancelar esta substituição?',
    summaryMeta: (day: string, times: string, className: string) =>
      `${day} · ${times} · ${className}`,
    reasonLabel: 'Motivo do cancelamento',
    reasonHelp: 'Os envolvidos receberão um aviso. O motivo fica visível no detalhe.',
    reasonNeeded: 'Informe o motivo para continuar.',
    cancelReasonNeeded: 'Informe o motivo para continuar. Os envolvidos receberão um aviso.',
    reasonPlaceholder: 'Ex.: a atividade foi remarcada',
    alreadyCancelled: 'Esta substituição já foi cancelada.',
    reasonTooLong: 'Use até 1000 caracteres.',
    completedOnlyAdmin: 'Esta substituição já foi concluída e só um administrador pode cancelá-la.',
    completedCancel:
      'Esta substituição já foi concluída. Depois de cancelada, não poderá ser reaberta, porque a data da aula já passou.',
    cancelled: 'Substituição cancelada. Aviso enviado aos envolvidos.',
    reopen: 'Reabrir substituição',
    reopenTitle: 'Reabrir esta substituição?',
    reopenWith: (name: string) =>
      `${name} precisará aceitar de novo, se ainda estiver disponível. Os conflitos de horário serão verificados de novo.`,
    reopenWithout:
      'A substituição volta para Aguardando substituto. Os conflitos de horário serão verificados de novo.',
    reopenConfirm: 'Reabrir',
    back: 'Voltar',
    reopenedToast: (substitute: string | null) =>
      substitute
        ? `Substituição reaberta. Aviso enviado a ${substitute}.`
        : 'Substituição reaberta. Aviso enviado à Direção de Ensino.',
    reopenedDropped: (name: string) =>
      `Substituição reaberta sem ${name}, que não está mais disponível neste horário.`,
    reopenPast: 'A data da aula já passou. Não é possível reabrir.',
    reopenInactive: (name: string) => `${name} tem o cadastro inativo. Não é possível reabrir.`,
    reopenNotInSchedule: (name: string) =>
      `Esta aula não está mais na grade de ${name}. Não é possível reabrir.`,
    reopenNonSchoolDay: (day: string) =>
      `${day} não é mais dia letivo no calendário. Não é possível reabrir.`,
    reopenFailedTitle: 'Não foi possível reabrir',
    reopenConflictTail: 'Registre uma nova substituição com outro horário.',
    viewRecord: 'Ver registro',
    understood: 'Entendi',
    pastNote:
      'Não é possível reabrir: a data da aula já passou. Registre uma nova substituição se precisar.',
    notFoundTitle: 'Substituição não encontrada',
    notFoundText: 'Ela pode ter sido removida ou o link está incorreto.',
  },
  profile: {
    signOut: 'Sair',
    signOutTitle: 'Sair da conta?',
    signOutText:
      'Você precisará entrar com o Google de novo. O token de notificações deste aparelho será removido.',
    signOutConfirm: 'Sair',
    signOutCancel: 'Voltar',
    roleChanged: (role: string) => `Seu perfil agora é ${role}`,
  },
  achievements: {
    title: 'Conquistas',
    levels: { BRONZE: 'Bronze', SILVER: 'Prata', GOLD: 'Ouro', DIAMOND: 'Diamante' },
    levelTitle: (level: string) => `Nível ${level}`,
    noLevel: 'Sem nível ainda',
    periods: (n: number) => (n === 1 ? '1 aula assumida' : `${n} aulas assumidas`),
    levelPeriods: (n: number) => `${n} aulas`,
    missing: (n: number, level: string) =>
      n === 1 ? `Falta 1 aula para ${level}` : `Faltam ${n} aulas para ${level}`,
    ofTarget: (current: number, target: number) => `${current} de ${target}`,
    topLevel: 'Você chegou ao nível mais alto.',
    levelProgress: 'Progresso até o próximo nível',
    latest: 'Últimas conquistas',
    none: 'Nenhuma conquista ainda. Elas aparecem aqui quando uma substituição em que você assumiu a aula é concluída.',
    seeAll: 'Ver todas as conquistas',
    loading: 'Carregando as conquistas',
    cardError: 'Não foi possível carregar as conquistas. O resto do Perfil continua funcionando.',
    retry: 'Tentar de novo',
    errorTitle: 'Não foi possível carregar as conquistas',
    errorText: 'Verifique a conexão e tente de novo.',
    offlineText: 'As conquistas precisam de internet. Tente de novo quando a conexão voltar.',
    summary: (unlocked: number, total: number) => `${unlocked} de ${total} conquistas`,
    summaryLevel: (level: string, periods: string) => `${level} · ${periods}`,
    groups: {
      FIRSTS: 'Primeiras vezes',
      MILESTONES: 'Marcos',
      COLLABORATION: 'Colaboração',
      ORGANIZATION: 'Organização',
    },
    footnote:
      'Contam só as substituições concluídas no app, desde o início do uso. As importadas por CSV não contam. Cada aula (período) assumida conta 1, na aplicação de atividades e na troca de aulas.',
    locked: 'Bloqueada',
    unlockedOn: (date: string) => `Desbloqueada em ${date}`,
    unlockedLabel: (name: string, date: string) => `${name}, desbloqueada em ${date}`,
    progressLabel: (name: string, progress: string) => `${name}, bloqueada, ${progress}`,
    lockedLabel: (name: string) => `${name}, bloqueada`,
    progress: (current: number, target: number, unit?: string) =>
      unit ? `${current} de ${target} ${unit}` : `${current} de ${target}`,
    remaining: (n: number) => (n === 1 ? 'Falta 1' : `Faltam ${n}`),
    shiftDone: 'Feito',
    shiftMissing: 'Ainda não',
    howTo: 'Como ganhar',
    unlockedIn: 'Desbloqueada na substituição de',
    seeSubstitution: 'Ver substituição',
    close: 'Fechar',
    names: {
      FIRST_SUBSTITUTION: 'Primeira substituição',
      FIRST_SWAP: 'Primeira troca de aula',
      LEVEL_BRONZE: 'Bronze',
      LEVEL_SILVER: 'Prata',
      LEVEL_GOLD: 'Ouro',
      LEVEL_DIAMOND: 'Diamante',
      LIFESAVER: 'Salva-vidas',
      LAST_MINUTE: 'Em cima da hora',
      QUICK_RESPONSE: 'Resposta rápida',
      SUPPORT_NETWORK: 'Rede de apoio',
      MULTI_COURSE: 'Multicurso',
      ALL_SHIFTS: 'Todos os turnos',
      SATURDAY_CLASS: 'Sábado letivo',
      PLANNER: 'Planejador(a)',
    },
    rules: {
      FIRST_SUBSTITUTION:
        'Assuma pela primeira vez a aula de outra pessoa, em qualquer modalidade.',
      FIRST_SWAP: 'Conclua a primeira troca de aula, de qualquer um dos lados.',
      LEVEL_BRONZE:
        'Assuma 5 aulas no total. Cada aula (período) conta 1, na aplicação de atividades e na troca de aulas.',
      LEVEL_SILVER:
        'Assuma 10 aulas no total. Cada aula (período) conta 1, na aplicação de atividades e na troca de aulas.',
      LEVEL_GOLD:
        'Assuma 25 aulas no total. Cada aula (período) conta 1, na aplicação de atividades e na troca de aulas.',
      LEVEL_DIAMOND:
        'Assuma 50 aulas no total. Cada aula (período) conta 1, na aplicação de atividades e na troca de aulas.',
      LIFESAVER: 'Assuma uma substituição que estava Aguardando substituto.',
      LAST_MINUTE: 'Aceite uma substituição para o mesmo dia.',
      QUICK_RESPONSE:
        'Aceite uma indicação em menos de 1 hora. O aceite feito pelo ADMIN em seu nome não conta.',
      SUPPORT_NETWORK: 'Substitua 5 colegas diferentes. Cada colega conta uma vez.',
      MULTI_COURSE: 'Substitua em 3 cursos diferentes.',
      ALL_SHIFTS: 'Substitua pelo menos uma aula de manhã, uma de tarde e uma de noite.',
      SATURDAY_CLASS: 'Substitua num sábado letivo.',
      PLANNER: 'Crie uma substituição com 7 dias ou mais de antecedência.',
    },
    units: {
      LEVEL_BRONZE: 'aulas',
      LEVEL_SILVER: 'aulas',
      LEVEL_GOLD: 'aulas',
      LEVEL_DIAMOND: 'aulas',
      SUPPORT_NETWORK: 'colegas',
      MULTI_COURSE: 'cursos',
      ALL_SHIFTS: 'turnos',
    } as Partial<Record<string, string>>,
    celebration: {
      overline: {
        single: 'Nova conquista',
        several: 'Novas conquistas',
        level: 'Novo nível',
        history: 'Novidade',
      },
      several: (n: number) => `${n} novas conquistas`,
      levelTitle: (level: string) => `Você chegou ao nível ${level}`,
      levelNext: (missing: number, level: string) =>
        missing === 1 ? `Falta 1 para ${level}.` : `Faltam ${missing} para ${level}.`,
      historyTitle: 'Suas substituições já contam',
      historyText:
        'Contamos as aulas que você assumiu desde o início do uso do app. As importadas por CSV não entram.',
      historyCount: (n: number) =>
        n === 1 ? '1 conquista desbloqueada' : `${n} conquistas desbloqueadas`,
      seeAll: 'Ver conquistas',
      close: 'Fechar',
      notNow: 'Agora não',
    },
    past: {
      FIRST_SUBSTITUTION: 'Você assumiu pela primeira vez a aula de outra pessoa.',
      FIRST_SWAP: 'Você concluiu sua primeira troca de aula.',
      LIFESAVER: 'Você assumiu uma substituição que estava Aguardando substituto.',
      LAST_MINUTE: 'Você aceitou uma substituição para o mesmo dia.',
      QUICK_RESPONSE: 'Você aceitou a indicação em menos de 1 hora.',
      SUPPORT_NETWORK: 'Você já substituiu 5 colegas diferentes.',
      MULTI_COURSE: 'Você já substituiu em 3 cursos diferentes.',
      ALL_SHIFTS: 'Você já substituiu de manhã, de tarde e de noite.',
      SATURDAY_CLASS: 'Você substituiu num sábado letivo.',
      PLANNER: 'Você criou uma substituição com 7 dias ou mais de antecedência.',
    } as Partial<Record<string, string>>,
    pastMilestone: (n: number) => `Você chegou a ${n} aulas assumidas.`,
  },
  diagnostics: {
    title: 'Diagnóstico',
    description: 'Verifica a conexão do app com a API e com o banco de dados.',
    apiUrl: 'Endereço da API',
    apiUrlMissing: 'Não configurado (EXPO_PUBLIC_API_URL)',
    variant: 'Variante do app',
    firebase: 'Firebase nativo',
    enabled: 'Configurado',
    disabled: 'Não configurado',
    checking: 'Verificando a API…',
    status: 'Status da API',
    database: 'Banco de dados',
    version: 'Versão da API',
    serverTime: 'Horário do servidor',
    up: 'Funcionando',
    down: 'Fora do ar',
    checkAgain: 'Verificar novamente',
    errorTitle: 'Não foi possível falar com a API',
    errorNotConfigured: 'Configure EXPO_PUBLIC_API_URL e gere o app de novo.',
    errorNetwork: 'Sem resposta do servidor. Confira a conexão e o endereço da API.',
    errorTimeout: 'A API demorou demais para responder.',
    errorInvalidResponse: 'A API respondeu num formato inesperado.',
    errorHttp: 'A API respondeu com erro.',
  },
} as const;
