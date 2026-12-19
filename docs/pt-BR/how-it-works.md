# Como funciona

[English](../how-it-works.md) | **Português**

O SubDoc organiza as aulas que um docente não pode dar. A pessoa pede um substituto pelo celular, o app mostra quem está livre naquele horário, o colega aceita e todos os envolvidos acompanham o resultado em tempo real.

## Quem usa

| Perfil | O que faz |
| --- | --- |
| **TEACHER** (docente) | Pede substituição das próprias aulas, responde às indicações que recebe, se oferece para aulas sem substituto e acompanha a semana e o histórico |
| **ADMIN** (administração) | Tudo o que o docente faz e mais: age em nome de docentes, mantém os cadastros (usuários, cursos, turmas, disciplinas, grade, calendário), importa e exporta planilhas e consulta o dashboard |

Ninguém se cadastra por conta própria. Um ADMIN autoriza cada pessoa pelo e-mail, e ela entra com a conta Google institucional. O primeiro ADMIN de um ambiente é criado por uma rotina executada uma única vez (veja [production.md](production.md)).

## As duas formas de cobrir uma aula

- **Aplicação de atividades** (`ACTIVITY_APPLICATION`): um colega livre aplica as atividades deixadas por quem vai faltar. Quem registra declara que as atividades existem. Pode começar sem substituto, para ser definido depois.
- **Troca de aulas** (`CLASS_SWAP`): dois docentes da **mesma turma** trocam de aula. Cada um dá a própria disciplina no horário do outro, em duas datas com no máximo 27 dias de diferença. Já começa com o outro docente e a aula dele escolhidos.

## O ciclo de uma substituição

```mermaid
stateDiagram-v2
  [*] --> PENDING_SUBSTITUTE: criada sem substituto
  [*] --> WAITING_CONFIRMATION: criada com substituto
  PENDING_SUBSTITUTE --> WAITING_CONFIRMATION: substituto definido
  PENDING_SUBSTITUTE --> CONFIRMED: um docente livre se oferece
  WAITING_CONFIRMATION --> CONFIRMED: aceite
  WAITING_CONFIRMATION --> PENDING_SUBSTITUTE: recusa ou remoção do substituto
  CONFIRMED --> PENDING_SUBSTITUTE: desistência ou remoção do substituto
  CONFIRMED --> WAITING_CONFIRMATION: edição ou troca do substituto
  CONFIRMED --> COMPLETED: a última aula terminou (automático)
  COMPLETED --> WAITING_CONFIRMATION: edição por um ADMIN
  COMPLETED --> PENDING_SUBSTITUTE: substituto removido por um ADMIN
  PENDING_SUBSTITUTE --> CANCELLED: cancelamento
  WAITING_CONFIRMATION --> CANCELLED: cancelamento
  CONFIRMED --> CANCELLED: cancelamento
  COMPLETED --> CANCELLED: cancelamento por um ADMIN
  CANCELLED --> WAITING_CONFIRMATION: reabertura com o substituto
  CANCELLED --> PENDING_SUBSTITUTE: reabertura sem substituto
```

| Status | No app |
| --- | --- |
| `PENDING_SUBSTITUTE` | Aguardando substituto |
| `WAITING_CONFIRMATION` | Aguardando confirmação |
| `CONFIRMED` | Confirmada |
| `COMPLETED` | Concluída |
| `CANCELLED` | Cancelada |

Ninguém marca uma substituição como concluída: uma rotina que roda a cada 15 minutos faz isso depois que a última aula termina. Uma substituição nunca é apagada, só cancelada. As condições exatas estão em [business-rules.md](business-rules.md).

## Um pedido típico, passo a passo

1. Ana abre **Nova substituição** e escolhe uma data. O app pede à API as aulas reais dela naquele dia, já com o calendário e as trocas confirmadas aplicados.
2. Ela escolhe a aula e os períodos, escreve a justificativa e confirma a declaração de atividades.
3. O app pede à API os candidatos. Os livres vêm primeiro, e os ocupados aparecem com o motivo.
4. Ela escolhe Bia e registra. Numa única transação, a API confere todas as regras de novo, grava a substituição, reserva o horário de Ana, de Bia e da turma, e grava as notificações.
5. Logo depois da gravação, o celular de Bia recebe o push. Ela abre o detalhe e aceita.
6. Ana recebe o push do aceite. A tela dela, que escuta o Firestore, muda sozinha para "Confirmada".
7. No dia, as duas recebem um lembrete às 06:30, e Bia recebe outro até uma hora antes da aula.
8. Depois da aula, a rotina conclui a substituição e atualiza as conquistas de quem participou.

## O que mais o app faz

- **Afastamento de vários dias:** um só formulário para até 30 dias. O app encontra todas as aulas do período, a pessoa decide o que fazer com cada uma, e quem precisa ser avisado recebe um aviso agrupado. Cada aula continua sendo uma substituição comum.
- **"Posso substituir":** quando uma aula fica sem substituto, os docentes livres naquele horário são avisados, e quem assumir primeiro fica com ela.
- **Revisão necessária:** quando uma mudança na grade, no calendário ou num cadastro atrapalha uma substituição futura, ela ganha um selo, e os envolvidos são avisados.
- **Conquistas:** 14 conquistas privadas e quatro níveis para quem substitui. Não há ranking, e ninguém vê as conquistas de colegas.
- **Dashboard, exportação CSV e importação CSV** para os ADMINs.
- **Termos de uso e privacidade:** cada pessoa aceita antes de usar o app e de novo quando eles mudam.

## As telas

| Área | Telas |
| --- | --- |
| Acesso | Verificação da sessão, login, acesso negado, acesso desativado, permissão de notificações, aceite dos termos, atualização necessária |
| Abas principais | Início (a semana), Histórico (pesquisa e filtros), Gestão (ADMIN), Notificações, Perfil |
| Substituição | Detalhe, nova e edição (4 passos), escolha do docente, escolha da aula da troca, e as janelas de aceitar, recusar, desistir, cancelar, reabrir e se oferecer |
| Afastamento | Assistente (período, justificativa, aulas, resumo), detalhe, cancelamento |
| Perfil | Conta, notificações, conquistas, termos de uso |
| Gestão | Dashboard, usuários, cursos, turmas e suas disciplinas, disciplinas, horários, grade, semestres, calendário, importação, exportação |
