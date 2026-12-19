export const termsOfUseTexts = {
  title: 'Termos de uso e privacidade',
  version: (version: string) => `Versão ${version}`,
  newVersion: 'Os termos mudaram. Leia a nova versão e aceite para continuar usando o app.',
  confirmation: 'Ao tocar em Aceitar, você confirma que leu os termos.',
  accept: 'Aceitar',
  decline: 'Agora não',
  offline: 'Sem conexão. Para aceitar, conecte-se à internet.',
  acceptError: 'Não foi possível registrar o aceite. Tente de novo.',
  declineTitle: 'Sair sem aceitar?',
  declineText:
    'Sem o aceite, não é possível usar o app. Você sai da conta e pode aceitar quando entrar de novo.',
  declineCancel: 'Voltar',
  declineConfirm: 'Sair',
  accepted: (version: string, when: string) => `Versão ${version} · aceita em ${when}`,
  profileAccepted: (date: string, version: string) => `Aceitos em ${date} · versão ${version}`,
};

export interface TermsSection {
  title?: string;
  body: (string | string[])[];
}

export function termsDocument({
  institution,
  contact,
}: {
  institution: string | null;
  contact: string | null;
}): TermsSection[] {
  return [
    {
      body: [
        'Este documento explica as regras de uso do SubDoc e como o app trata os seus dados. Para usar o app, é preciso ler e aceitar este documento no primeiro acesso e, depois, sempre que ele mudar.',
      ],
    },
    {
      title: '1. O que é o SubDoc',
      body: [
        'O SubDoc é um aplicativo para organizar substituições de aulas e trocas entre docentes do campus. Com ele, é possível registrar uma substituição ou um afastamento, indicar substituto, aceitar ou recusar uma indicação, acompanhar a grade e receber avisos.',
        'O app foi criado como Trabalho de Conclusão de Curso e é oferecido sem custo. Ele não substitui as normas e os procedimentos do campus.',
      ],
    },
    {
      title: '2. Quem responde pelos dados',
      body: [
        `Responsável pelo tratamento dos dados pessoais (controlador, nos termos da Lei Geral de Proteção de Dados, a LGPD): ${institution ?? 'a instituição de ensino que oferece o app'}. Essa instituição decide como o app é usado no campus.`,
        `Canal para dúvidas e pedidos sobre dados: ${contact ?? 'a administração do campus'}.`,
      ],
    },
    {
      title: '3. Quem pode usar',
      body: [
        'Só usa o app quem tem cadastro feito pela administração do campus, entrando com a conta Google institucional. Cada acesso é pessoal: não compartilhe sua conta. A administração pode desativar um acesso quando a pessoa deixa de atuar no campus.',
      ],
    },
    {
      title: '4. Regras de uso',
      body: [
        'Ao usar o SubDoc, você se compromete a:',
        [
          'registrar informações verdadeiras;',
          'usar os dados de colegas só para organizar as aulas;',
          'não tentar acessar dados ou funções que não são do seu perfil, nem atrapalhar o funcionamento do app.',
        ],
        'Sobre a justificativa:',
        [
          'escreva só o necessário;',
          '**evite informar diagnóstico, doença, exame ou outro dado de saúde**, porque esse tipo de informação recebe proteção especial da LGPD;',
          'se a sua situação exigir esses detalhes, trate deles diretamente com o campus.',
        ],
      ],
    },
    {
      title: '5. Quais dados o app usa',
      body: [
        '**Nome, e-mail institucional e foto da conta Google**\nPara quê: identificar você e permitir a escolha de substitutos.\nQuem vê: todas as pessoas com acesso ao app.',
        '**Perfil, data de cadastro, último acesso e situação (ativo ou inativo)**\nPara quê: controlar o acesso.\nQuem vê: você e a administração. A situação também aparece para as demais pessoas.',
        '**Grade de aulas**\nPara quê: montar a agenda e encontrar substitutos.\nQuem vê: todas as pessoas com acesso ao app.',
        '**Substituições, trocas e afastamentos (datas, aulas, participantes e situação)**\nPara quê: organizar as aulas e manter o histórico.\nQuem vê: todas as pessoas com acesso ao app.',
        '**Motivo de cancelamento**\nPara quê: explicar por que a substituição foi cancelada.\nQuem vê: todas as pessoas com acesso ao app.',
        '**Justificativa**\nPara quê: registrar o motivo da substituição.\nQuem vê: quem pediu, quem substitui e quem participa da troca. A administração também vê e pode exportar em planilha.',
        '**Motivo de recusa ou desistência**\nPara quê: informar quem precisa reorganizar a aula.\nQuem vê: quem escreveu, quem pediu e a administração.',
        '**Conquistas**\nPara quê: reconhecer as substituições feitas.\nQuem vê: você, no seu Perfil.',
        '**Identificação do aparelho, versão do app e código de notificação**\nPara quê: enviar os avisos ao seu celular.\nQuem vê: só o sistema.',
        '**Avisos recebidos**\nPara quê: mostrar a lista de notificações.\nQuem vê: você.',
        '**Registros técnicos do servidor**\nPara quê: manter o app seguro e investigar falhas.\nQuem vê: quem administra o sistema.',
        '**Data e versão do aceite destes termos**\nPara quê: comprovar o aceite.\nQuem vê: você e a administração.',
        'Os dados de cadastro e a grade vêm do campus, que pode cadastrá-los antes do seu primeiro acesso. A foto vem da sua conta Google, no momento do login.',
        'O app não usa publicidade, não vende dados e não usa ferramentas de análise de comportamento.',
      ],
    },
    {
      title: '6. Por que os dados são tratados',
      body: [
        'Os dados são usados para organizar as atividades de ensino do campus, nas hipóteses previstas na LGPD.',
      ],
    },
    {
      title: '7. Com quem os dados são compartilhados',
      body: [
        'O app funciona sobre serviços do Google, que tratam os dados em nome do campus:',
        [
          '**Google Sign-In e Firebase Authentication:** login;',
          '**Firebase Cloud Firestore e Google Cloud Run:** banco de dados e servidor, na região de São Paulo;',
          '**Firebase Cloud Messaging:** envio dos avisos.',
        ],
        'Alguns desses serviços podem tratar dados fora do Brasil, o que a LGPD chama de transferência internacional de dados. Os dados não são vendidos nem cedidos a outras empresas. Podem ser informados a autoridades quando a lei exigir.',
      ],
    },
    {
      title: '8. Por quanto tempo os dados ficam guardados',
      body: [
        '**Avisos**\nPrazo: 12 meses, depois são apagados automaticamente.',
        '**Arquivos de importação**\nPrazo: 30 dias, depois são apagados automaticamente. Os dados importados continuam no cadastro.',
        '**Identificação do aparelho**\nPrazo: até você sair da conta, ter o acesso desativado ou o aparelho deixar de receber os avisos.',
        '**Cópia local no celular**\nPrazo: até você sair da conta. O app guarda alguns dados no aparelho para funcionar melhor, inclusive justificativas que você pode ver.',
        '**Cadastro, substituições e histórico**\nPrazo: enquanto o campus usar o app. Desativar uma pessoa não apaga o histórico. O prazo final segue as regras do campus.',
        '**Registros técnicos do servidor**\nPrazo: por um prazo curto, definido na configuração do servidor.',
        '**Aceite destes termos**\nPrazo: enquanto for necessário para comprovar o aceite.',
      ],
    },
    {
      title: '9. Seus direitos',
      body: [
        'Pela LGPD, você pode pedir ao campus a confirmação e o acesso aos seus dados, a correção de dados incorretos, informações sobre o compartilhamento e, quando a lei permitir, a anonimização ou a exclusão.',
        'O histórico das substituições pode ser mantido quando for necessário para cumprir obrigações do campus. Os pedidos são feitos pelo canal da seção 2.',
      ],
    },
    {
      title: '10. Segurança',
      body: [
        'O acesso exige a conta institucional, e cada perfil só vê o que lhe cabe. A comunicação com o servidor é criptografada. O app não entra no backup automático do Google no celular. Nenhum sistema é totalmente imune a falhas, por isso proteja o seu celular e saia da conta se outra pessoa usar o aparelho.',
        'Os avisos podem aparecer na tela de bloqueio do celular. Se preferir, ajuste isso nas configurações do aparelho.',
      ],
    },
    {
      title: '11. Disponibilidade e responsabilidade',
      body: [
        'O SubDoc é oferecido no estado em que se encontra, sem garantia de funcionamento contínuo. Ele pode passar por manutenção, mudar ou deixar de ser oferecido. Em caso de indisponibilidade, as substituições devem seguir o procedimento normal do campus.',
      ],
    },
    {
      title: '12. Marca e código',
      body: [
        'A marca da instituição é usada com autorização e pertence a ela. O código do app, quando publicado, será distribuído sob a licença PolyForm Strict 1.0.0: pode ser lido e usado sem fins comerciais, mas não pode ser alterado nem redistribuído sem autorização do autor. Essa licença não cobre a marca nem os dados do campus.',
      ],
    },
    {
      title: '13. Mudanças nestes termos',
      body: [
        'Quando este documento mudar de forma relevante, o app mostra a nova versão e pede um novo aceite. Você pode reler a versão atual a qualquer momento no Perfil.',
      ],
    },
    {
      title: '14. Se você não aceitar',
      body: [
        'Sem o aceite, não é possível usar o app. Nesse caso, procure a administração do campus, que pode registrar substituições em seu nome. Aceitar confirma que você leu estas regras e sabe como seus dados são tratados. Os dados de cadastro e a grade continuam com o campus, porque fazem parte da organização das aulas.',
      ],
    },
  ];
}
