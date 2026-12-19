# Arquitetura

[English](../architecture.md) | **Português**

## Visão geral

```mermaid
flowchart LR
  subgraph Celular
    APP["App<br/>React Native + Expo"]
  end
  subgraph Firebase
    AUTH["Firebase Authentication<br/>login Google"]
    FS[("Cloud Firestore")]
    FCM["Cloud Messaging"]
  end
  subgraph GCP["Google Cloud"]
    API["API<br/>Spring Boot no Cloud Run"]
    SCH["Cloud Scheduler"]
  end
  APP -- "login" --> AUTH
  APP -- "leituras ao vivo (Security Rules)" --> FS
  APP -- "toda escrita e as consultas com regras" --> API
  API -- "Admin SDK, transações" --> FS
  API -- "claims, revogação" --> AUTH
  API -- "push" --> FCM
  FCM --> APP
  SCH -- "token OIDC" --> API
```

Duas decisões definem todo o resto:

1. **As leituras simples são diretas, e as escritas passam pela API.** O app escuta o Firestore, então as telas se atualizam sozinhas e continuam mostrando o que foi lido por último quando a conexão cai. As Security Rules só permitem leitura, com uma exceção: cada pessoa pode marcar a própria notificação como lida.
2. **A API é a única autoridade das regras de negócio.** O app esconde as ações que a pessoa não pode fazer, mas só como dica. A API decide de novo, dentro da transação que grava.

## Repositório

| Pasta | O que é |
| --- | --- |
| `app/` | O app Android: React Native 0.86, Expo SDK 57, TypeScript (strict), Expo Router, TanStack Query, Zod |
| `backend/` | A API: Spring Boot 4.0, Java 21 (records, virtual threads), Maven, Firebase Admin SDK |
| `firebase/` | Security Rules, índices e políticas de TTL, configuração dos emuladores e os testes das Rules |
| `contracts/` | O contrato OpenAPI 3.1, fonte da verdade entre o app e a API, e os dados de teste usados pelos dois lados |
| `tools/` | Script de deploy, criação do primeiro ADMIN, dados para os emuladores |
| `docs/` | Esta documentação |

## Backend

O código é dividido por módulo de negócio, e cada módulo é hexagonal:

```text
<módulo>/
├── domain/        regras puras: records, enums e políticas, sem Spring e sem Firebase
├── application/   casos de uso e as portas de que eles precisam (application/port)
└── adapter/       web (controllers), firestore, fcm, config
```

| Módulo | Responsabilidade |
| --- | --- |
| `shared` | `DomainException`, `ProblemCode` e outros tipos usados por todos os módulos |
| `identity` | Usuários, autorização por e-mail, sessões, aceite dos termos, primeiro ADMIN |
| `academic` | Cursos, turmas, disciplinas, ofertas, horários, grade, semestres, calendário e a grade efetiva |
| `substitution` | O agregado da substituição, trocas, afastamentos, conflitos, dependências, conquistas e a maior parte das etapas das rotinas |
| `notification` | Fila de notificações, envio de push, aparelhos |
| `reporting` | Dashboard e exportação CSV |
| `importing` | Importação CSV |
| `maintenance` | As tarefas deixadas para depois da gravação: revalidação e efeitos da desativação |
| `platform` | Configuração, segurança, respostas de erro, limites, logs, Firebase, saúde |

As classes que vale a pena ler primeiro:

| Classe | Por quê |
| --- | --- |
| `substitution/domain/Substitution` | Todas as transições de status |
| `substitution/domain/ConflictDetector` | Os conflitos de horário |
| `substitution/domain/SwapShapePolicy` | O formato de uma troca de aulas |
| `substitution/domain/AvailabilityReleasePolicy` | Quais aulas uma troca confirmada muda de lugar |
| `academic/domain/EffectiveScheduleService` | Quais aulas acontecem de fato numa data |
| `substitution/domain/NotificationPolicy` | Quem é avisado de quê |
| `substitution/domain/AchievementRules` | Como as conquistas são desbloqueadas |
| `platform/web/problem/ProblemStatuses` | Qual status HTTP cada código de erro tem |

## App

As camadas apontam para dentro: `presentation → domain ← data`. O ESLint falha se um import quebrar isso.

```text
app/src/
├── app/            rotas do Expo Router (arquivos curtos)
├── presentation/   telas, componentes, hooks, tema, textos em pt-BR
├── domain/         modelos, enums, políticas, datas e validação, sem React e sem Firebase
├── data/           cliente da API, esquemas do Firestore, repositórios
├── services/       sessão, configuração, push, conectividade, arquivos
└── firebase/       a única pasta que importa os SDKs do Firebase
```

- Os tipos da API (`src/data/api/schema.gen.ts`) são gerados do contrato com `npm run gen:api`. O CI falha se estiverem desatualizados.
- Os documentos lidos do Firestore são conferidos antes de chegar às telas; um que não tenha o formato certo fica de fora.
- Os dados ao vivo vêm de listeners do Firestore, e as respostas da API passam pelo TanStack Query.
- Sair da conta apaga os dados locais do aparelho.

## Autenticação e autorização

```mermaid
sequenceDiagram
  participant App
  participant Google
  participant Auth as Firebase Auth
  participant API
  App->>Google: escolhe a conta
  Google-->>App: ID token do Google
  App->>Auth: login
  Auth-->>App: ID token do Firebase
  App->>API: POST /v1/session
  Note over API: conta Google verificada? domínio permitido?<br/>e-mail autorizado? usuário ativo?
  API->>Auth: grava a claim app_user_id (1º login)
  API-->>App: o usuário
  App->>Auth: renova o token
  App->>API: próximas chamadas, com o ID token do Firebase
```

1. O token precisa vir de uma **conta Google verificada**.
2. O **domínio** depois do último `@` precisa ser exatamente um dos permitidos, ou o endereço precisa estar na lista curta de e-mails avulsos.
3. O e-mail precisa ter sido **autorizado** por um ADMIN.
4. O usuário precisa estar **ativo**.

Uma conta recusada pela verificação 2 ou 3 é apagada do Firebase Authentication. Daí em diante, a API lê o usuário no Firestore **a cada requisição**, então uma desativação vale na hora, mesmo com um token válido. As Security Rules fazem verificações equivalentes nas leituras diretas. O usuário fica vinculado à primeira conta do Firebase que entrar, e um ADMIN pode desfazer esse vínculo ("Redefinir acesso").

As rotas `/internal/jobs/**` têm uma cadeia de segurança própria. Elas só aceitam um token OIDC assinado pelo Google, cuja audiência seja a URL do serviço e cuja conta seja a configurada. Sem essa configuração, recusam todas as chamadas.

## Concorrência

Duas pessoas podem pedir o mesmo docente no mesmo instante. O Firestore não tem restrição de unicidade, então a API reserva o horário explicitamente:

- `schedule_locks` tem um documento **por docente por dia** e um **por turma por dia**, com os intervalos ocupados.
- Um comando que ocupa ou libera horário lê e grava as reservas envolvidas na mesma transação da substituição. Se duas transações tocam a mesma reserva, o Firestore deixa uma gravar e repete a outra, que então enxerga o conflito e responde 409.
- Os conflitos comparam **intervalos de horário**, nunca o id do período, porque cursos diferentes podem ter períodos que se sobrepõem.
- `grid_locks` faz o mesmo para a grade semanal.

Há mais duas proteções:

- **`If-Match`** com a `version` do registro em toda edição: se outra pessoa alterou antes, a resposta é 412; sem o cabeçalho, 428.
- **`Idempotency-Key`** na criação: um toque repetido ou uma nova tentativa devolve o primeiro resultado em vez de duplicar.

## Trabalho depois da gravação

O trabalho mais demorado é gravado como um documento pendente na mesma transação e executado logo depois. Se o processo parar no meio, a próxima execução do `tick` termina.

| Trabalho | Onde fica esperando |
| --- | --- |
| Notificações push | `notifications`, com `delivery.push_status = PENDING` |
| Revalidar substituições depois de mudança na grade, no calendário ou num cadastro | `maintenance_tasks`, tipo `REVALIDATE` |
| Desfazer as substituições de um usuário desativado | `maintenance_tasks`, tipo `DEACTIVATION_CASCADE` |
| Avisar os docentes livres sobre uma aula sem substituto | `substitute_needed_tasks` |

## Rotinas agendadas

| Rotina | Quando (America/Sao_Paulo) | O que faz, em ordem |
| --- | --- | --- |
| `POST /internal/jobs/tick` | A cada 15 minutos | Conclui as substituições confirmadas que terminaram; retoma as tarefas de manutenção; limpa o índice de dependências; grava os lembretes de uma hora antes; retoma os avisos de aula sem substituto; avalia as conquistas; reenvia os pushes pendentes |
| `POST /internal/jobs/daily-reminder` | 06:30 | Grava os lembretes das substituições confirmadas do dia. Não faz nada em dia sem aula |

Cada etapa tem um limite de tempo e continua na execução seguinte. Cada gravação é uma transação sobre o estado atual, e os lembretes têm id fixo, então rodar uma rotina duas vezes não causa problema.

## Resumo de segurança

- Não existe arquivo de chave da API: o Cloud Run usa a própria conta de serviço. O `google-services.json` do app nunca vai para o git.
- A justificativa fica num documento separado, porque as Rules não conseguem esconder um só campo. Só os participantes e os ADMINs a leem.
- O push nunca leva justificativa nem motivo.
- Limites: 60 escritas por minuto por usuário (contadas por instância), 1 MB por corpo de requisição, e 10 MB e 5.000 linhas por arquivo de importação.
- As células do CSV exportado que começam com `=`, `+`, `-`, `@`, TAB ou CR recebem um prefixo, para a planilha não as executar como fórmula.
- O backup do Android está desligado.
- As imagens Docker e as GitHub Actions são fixadas por digest.
- O `backend/pom.xml` troca as versões do Tomcat, do Jackson e do httpcore que vêm com o Spring Boot 4.0.8 por versões corrigidas, por causa de alertas de segurança. Remova cada troca quando o Spring Boot trouxer aquela versão ou uma mais nova.
