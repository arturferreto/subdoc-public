# Regras de negócio

[English](../business-rules.md) | **Português**

As regras que a API faz valer. Os códigos entre parênteses, como (M-07), são os identificadores das decisões originais. Eles também aparecem no contrato e em algumas mensagens de erro, e [decisions.md](decisions.md) explica cada um.

Todas as datas e horários são em `America/Sao_Paulo`, pelo relógio do servidor e nunca pelo do celular.

## Acesso

- Só entra uma conta Google verificada, com e-mail de um domínio permitido (igual, depois do último `@`) ou da lista curta de e-mails avulsos (O-07).
- Só entra quem um ADMIN autorizou. O e-mail é único e não pode ser editado (M-08). Um e-mail errado se resolve desativando o usuário e cadastrando outro.
- Sempre existe pelo menos um ADMIN ativo: o último não pode ser desativado nem rebaixado.
- Um ADMIN não pode redefinir o próprio acesso.
- O app pede o aceite dos termos de uso e privacidade antes de qualquer outra coisa, e de novo a cada versão nova (V-09). A API registra o aceite, mas não bloqueia as outras rotas por falta dele.

## Quem vê o quê

| Informação | Quem vê |
| --- | --- |
| Substituições, pessoas, aulas, datas, status | Todo usuário válido |
| Justificativa | Solicitante, substituto atual e ADMINs (M-02) |
| Motivo de recusa ou desistência | Solicitante, quem escreveu e ADMINs (P35) |
| Motivo de cancelamento | Todo usuário válido (P35) |
| Conquistas | Só a própria pessoa (V-03) |
| Dashboard, exportação, importação, gestão | ADMINs |

## Criar uma substituição

- Um TEACHER só registra as próprias aulas. Um ADMIN pode registrar em nome de qualquer docente elegível e, nesse caso, escreve a justificativa e faz a declaração (M-08).
- A data é hoje ou depois. Hoje é sempre permitido, mesmo depois da aula (M-01). As antigas só entram pela importação.
- A data precisa ser dia letivo: não pode ser feriado, recesso nem domingo, e sábado só quando for um sábado letivo cadastrado (M-09, P34).
- A aula precisa estar na **grade efetiva** do solicitante naquela data, inclusive quando um ADMIN registra (M-08, P36).
- São de 1 a 12 períodos, sem repetição.
- A justificativa é obrigatória, com até 255 caracteres. Os outros motivos têm até 1.000.
- Uma aplicação de atividades (`ACTIVITY_APPLICATION`) exige a declaração de atividades, refeita a cada edição.
- Uma troca de aulas (`CLASS_SWAP`) já precisa nascer com o lado da troca. Só uma aplicação de atividades pode começar sem substituto.

### Grade efetiva

O que a pessoa realmente dá de aula numa data, calculado nesta ordem:

1. Em feriado ou recesso, não há aula.
2. Um sábado letivo usa as aulas do dia da semana que ele segue.
3. Os outros dias usam as aulas ativas daquele dia da semana cuja vigência inclui a data.
4. Uma aula que a pessoa **mudou de lugar** numa troca confirmada sai da grade (P42).
5. Uma aula que a pessoa **recebeu** numa troca confirmada entra na grade (P43).

Quem vai faltar não fica livre no horário da própria ausência: só o lado da troca libera horário (P42).

## Quem pode substituir

- Todo TEACHER ativo, com ou sem aulas na grade, e os ADMINs ativos que têm aula vigente naquela data (M-07).
- Nunca o próprio solicitante.
- Numa troca, só quem dá aula para a mesma turma, segundo a grade (M-03, V-01).
- Quem já recusou pode ser indicado de novo.

A lista mostra primeiro os livres e depois os ocupados, com o motivo. Ela é só uma dica: a gravação confere tudo de novo.

## Conflitos

Conferidos dentro da transação, por sobreposição de horário:

| Nº | Regra | Código |
| --- | --- | --- |
| 1 | Solicitante e substituto são pessoas diferentes | `REQUESTER_IS_SUBSTITUTE` |
| 2 | O solicitante não está em outra substituição nesse horário | `REQUESTER_SCHEDULE_CONFLICT` |
| 3 | O substituto não está em outra substituição nesse horário | `SUBSTITUTE_SCHEDULE_CONFLICT` |
| 4 | O substituto não tem aula normal nesse horário, pela grade efetiva | `SUBSTITUTE_REGULAR_CLASS_CONFLICT` |
| 5 | A turma não está na substituição de outro docente nesse horário | `CLASS_SCHEDULE_CONFLICT` |
| 6 | O mesmo solicitante não tem outra para a turma nesse horário | `DUPLICATE_SUBSTITUTION` |
| 7 | Numa troca, as regras acima valem também para o lado da troca, com o solicitante no papel de quem dá a aula | Os mesmos, com `side = SWAP` |

O substituto indicado já fica com o horário reservado, mesmo antes de responder.

## Troca de aulas

- As duas aulas são da **mesma turma**; as disciplinas podem ser diferentes (M-03).
- A aula da troca precisa estar na grade efetiva do outro docente (P37).
- A data da troca é a data original ou até 27 dias depois (R-06). No mesmo dia, as duas aulas não podem se sobrepor.
- O lado da troca tem no máximo tantos períodos quanto o original. Conta a quantidade, não a duração (R-01).
- Quem aceita é o docente da troca.
- Recusa, desistência ou remoção desfazem todo o lado da troca. A substituição volta para `PENDING_SUBSTITUTE` até o solicitante escolher outro docente **e** outra aula.
- Ela aparece na semana de cada data e é concluída depois da última das duas aulas.

## O que cada pessoa pode fazer

"ADMIN", abaixo, inclui o ADMIN que também é o solicitante.

| Ação | Quem | Em que status | Resultado |
| --- | --- | --- | --- |
| Definir ou trocar o substituto | Solicitante, ADMIN | Qualquer um, menos `CANCELLED`; `COMPLETED` só por um ADMIN | `WAITING_CONFIRMATION` |
| Remover o substituto | Solicitante, ADMIN | Como acima | `PENDING_SUBSTITUTE` |
| Editar aula, data, períodos, modalidade ou troca | Solicitante, ADMIN | Como acima | `WAITING_CONFIRMATION` com substituto, `PENDING_SUBSTITUTE` sem |
| Editar a justificativa | Só o solicitante | Qualquer um, menos `COMPLETED` e `CANCELLED` | O mesmo status |
| Aceitar | Substituto indicado, ou um ADMIN em nome dele | `WAITING_CONFIRMATION` | `CONFIRMED` |
| Recusar, com motivo | Como acima | `WAITING_CONFIRMATION` | `PENDING_SUBSTITUTE` |
| Desistir, com motivo | Só o substituto, antes de começar o primeiro período (P31) | `CONFIRMED` | `PENDING_SUBSTITUTE` |
| Se oferecer ("Posso substituir") | Um TEACHER livre que não é o solicitante, antes de começar o primeiro período | `PENDING_SUBSTITUTE`, e não pode ser troca | `CONFIRMED` |
| Cancelar, com motivo | Solicitante, ADMIN | Qualquer um, menos `CANCELLED`; `COMPLETED` só por um ADMIN | `CANCELLED` |
| Reabrir | Solicitante, ADMIN | `CANCELLED`, com data de hoje ou depois | `WAITING_CONFIRMATION` ou `PENDING_SUBSTITUTE` |
| Trocar o solicitante | Ninguém (M-08) | — | — |
| Concluir | Só a rotina automática | `CONFIRMED`, depois da última aula | `COMPLETED` |

Detalhes:

- Aceitar e recusar continuam possíveis depois da data. Um aceite tardio é concluído na execução seguinte da rotina.
- Editar uma substituição passada mantém a data; uma data nova precisa ser hoje ou depois (R-05).
- Toda edição relevante de uma confirmada pede um novo aceite. A correção de uma concluída por um ADMIN também (M-06).
- A reabertura confere todas as regras de novo. Se só o substituto, ou o lado da troca, não serve mais, ela reabre sem ele e informa isso (`substitute_dropped`) (M-04, P38).

## Dependências entre substituições

Uma troca confirmada muda aulas de lugar, então outra substituição pode só ser possível por causa dela. Por exemplo: Maria mudou a aula de sexta numa troca e, livre na sexta, aceitou substituir João. A substituição de João **depende** da troca.

Enquanto houver uma dependente, a troca não pode ser desfeita: alterar, desistir e cancelar respondem 409 `DEPENDENT_SUBSTITUTION_EXISTS`, com a lista das dependentes (P41). Isso vale também para ADMINs, e uma dependente já concluída continua contando. É preciso resolver a dependente primeiro. Aceitar, editar a justificativa e concluir automaticamente nunca são bloqueados.

A única exceção é a desativação de um usuário, que nunca é bloqueada (P44). As substituições que ficam sem a troca ganham o selo de revisão.

## Revisão necessária

Uma substituição futura é conferida de novo quando muda uma aula da grade, um evento do calendário ou um período, e quando um cadastro usado por ela é desativado ou reativado (M-12, P40). Se ela não passa mais:

- mantém o status e ganha o selo "Revisão necessária", com o motivo;
- o solicitante, o substituto e os ADMINs são avisados;
- o selo sai sozinho quando a substituição é editada ou volta a passar, e também na conclusão;
- nada é bloqueado: a substituição ainda é concluída (P33).

## Desativar um usuário

O acesso termina na hora, as sessões são revogadas e os aparelhos são removidos. Depois, para cada substituição aberta que ainda não começou (M-13, P39):

- se a pessoa é a solicitante, a substituição é cancelada com o motivo `REQUESTER_DEACTIVATED`;
- se é a substituta, ela sai, e a substituição volta para `PENDING_SUBSTITUTE`.

Antes de confirmar, o ADMIN vê quantas serão afetadas.

## Afastamento de vários dias

- Um período de até 30 dias, a partir de hoje, com no máximo 200 aulas (V-04).
- As aulas vêm da grade efetiva do período. Dias sem aula são pulados, e os sábados letivos entram.
- Uma só justificativa e uma só declaração de atividades valem para todas.
- Cada aula precisa de uma decisão: um substituto, uma troca ou "Definir depois". Uma troca não pode devolver uma aula dentro do mesmo período.
- Cada aula é uma substituição comum, gravada na própria transação. Uma que falha não impede as outras:
  - um conflito do solicitante ou da turma deixa aquela aula de fora;
  - um substituto que não pode mais fica de fora, e a aula é registrada sem substituto;
  - uma troca que não dá certo vira aplicação de atividades sem substituto.
- Aceitar, cancelar e alterar a justificativa podem ser feitos para o grupo todo, com um resultado por aula. Aceitar em grupo é só para o substituto, e alterar a justificativa, só para o solicitante.
- Cancelar o grupo pula as aulas já concluídas ou canceladas.
- O período não pode ser alterado depois.

## "Posso substituir"

Toda vez que uma aula fica sem substituto (criada sem um, recusa, desistência, remoção, reabertura sem substituto ou desativação do substituto), a API avisa os docentes livres naquele horário (V-10):

- só para uma aplicação de atividades que ainda não começou, em dia letivo;
- não avisa o solicitante, quem fez a ação, quem acabou de sair daquela aula nem os ADMINs, que têm um aviso próprio;
- só avisa quem tem um aparelho com a versão 1.1.0 do app ou mais nova;
- num afastamento, agrupa tudo num só aviso.

Quem assumir primeiro fica com a aula, **já confirmada**. Os outros que tentarem veem que ela já foi assumida. O recurso inteiro fica desligado até `APP_VOLUNTEER_BROADCAST_ENABLED=true`.

## Conquistas

- Contam as substituições concluídas e registradas no app, nos dois lados de uma troca. As importadas não contam (V-03).
- Os níveis contam períodos, não substituições.
- A avaliação é feita pela rotina, depois de cada conclusão. Um nível ou uma conquista já alcançados nunca se perdem.
- `PLANNER` é para o solicitante que registrou o próprio pedido. As outras são para quem assume aulas.
- O que o histórico já dava quando o recurso foi lançado foi desbloqueado sem notificação.

## Notificações

Só por push, além da lista dentro do app. Ninguém é avisado da própria ação (N-03), e usuários inativos não recebem nada. Quem é participante e também ADMIN recebe um aviso só por evento.

| Evento | Quem é avisado | Tipo |
| --- | --- | --- |
| Criada com substituto | Substituto | `SUBSTITUTE_REQUESTED` |
| | ADMINs | `ADMIN_NEW_SUBSTITUTION` |
| Criada sem substituto | ADMINs | `ADMIN_PENDING_SUBSTITUTE` |
| Criada por um ADMIN em nome de um docente | Solicitante | `SUBSTITUTION_CREATED_FOR_YOU` |
| Substituto definido ou trocado | Novo substituto | `SUBSTITUTE_REQUESTED` |
| | Substituto anterior | `SUBSTITUTE_REMOVED` |
| | Solicitante, se foi um ADMIN que fez | `SUBSTITUTION_UPDATED` |
| Substituto removido | Quem foi removido, e o solicitante se foi um ADMIN que fez | `SUBSTITUTE_REMOVED` |
| | ADMINs | `ADMIN_PENDING_SUBSTITUTE` |
| Editada | Substituto, e o solicitante se foi um ADMIN que fez | `SUBSTITUTION_UPDATED` |
| Aceita | Solicitante | `SUBSTITUTE_ACCEPTED` |
| Recusada | Solicitante | `SUBSTITUTE_DECLINED` |
| | ADMINs | `ADMIN_PENDING_SUBSTITUTE` |
| Aceita ou recusada por um ADMIN em nome do substituto | Substituto | `ACTED_ON_YOUR_BEHALF` |
| Desistência | Solicitante e ADMINs | `SUBSTITUTE_WITHDRAWN` |
| Cancelada | Solicitante e substituto, e os ADMINs se estava sem substituto | `SUBSTITUTION_CANCELLED` |
| Reaberta com o substituto | Substituto | `SUBSTITUTE_REQUESTED` |
| Reaberta sem substituto | ADMINs | `ADMIN_PENDING_SUBSTITUTE` |
| Reaberta por um ADMIN | Solicitante | `SUBSTITUTION_REOPENED` |
| Revisão necessária | Solicitante, substituto e ADMINs | `REVIEW_REQUIRED` |
| Solicitante desativado | Substituto | `SUBSTITUTION_AUTO_CANCELLED` |
| Substituto desativado | Solicitante | `SUBSTITUTE_REMOVED` |
| | ADMINs | `ADMIN_PENDING_SUBSTITUTE` |
| Aula sem substituto | Docentes livres | `SUBSTITUTE_NEEDED` |
| Aula assumida por quem se ofereceu | Solicitante e ADMINs | `SUBSTITUTE_VOLUNTEERED` |
| 06:30 do dia, se confirmada | Solicitante e substituto | `DAILY_REMINDER` |
| Até 1 hora antes, se confirmada | Quem vai dar a aula | `SUBSTITUTION_STARTING_SOON` |
| Algo desbloqueado | A própria pessoa | `ACHIEVEMENT_UNLOCKED`, ou `LEVEL_UP` quando só o nível é novo |

- Editar a justificativa e a conclusão automática não avisam ninguém.
- O lembrete de uma hora é gravado pela rotina de 15 minutos, então normalmente chega entre 60 e 45 minutos antes. Ele não sai para aulas que começam até as 07:45, porque o das 06:30 já é próximo, e espera 15 minutos depois da confirmação.
- Um push que falha é tentado de novo pela rotina, até 5 tentativas no total. A espera começa em 15 minutos e dobra a cada vez.
- Uma ação em grupo num afastamento manda um aviso por pessoa, e não um por aula.

## Grade e calendário

- Um docente não pode estar em duas aulas ao mesmo tempo, nem uma turma pode ter dois docentes ao mesmo tempo, considerando o dia da semana, o intervalo de horário e a vigência (M-11).
- As aulas normais são de segunda a sexta. Aula no sábado só existe por um sábado letivo.
- São no máximo dois semestres por ano. Eles não se sobrepõem, e o primeiro termina antes de o segundo começar.
- Um sábado letivo é um dia só, precisa cair num sábado e não pode coincidir com feriado ou recesso.
- Mudar o horário de um período já usado cria uma versão nova e desativa a antiga, para o passado manter os horários que tinha.
- Cursos (sigla), disciplinas (nome), turmas (curso + nome + ano) e períodos (turno + horários) são únicos. Maiúsculas e espaços extras não fazem diferença, e os inativos contam.

## Histórico

- Todo usuário válido pode pesquisar, por docente, curso, turma, disciplina, status, modalidade e intervalo de datas. A semana usa os mesmos dados.
- A ordem é da mais recente para a mais antiga, e o filtro é pela data original.
- A pesquisa por docente encontra os participantes atuais, não quem recusou ou saiu.
- Os nomes são os da época.

## Dashboard

- A referência é a data original. Uma troca conta como uma, e as canceladas não contam.
- Semana, mês e ano são comparados com o período anterior. O semestre usa os semestres cadastrados e é comparado com o anterior. Um intervalo personalizado é comparado com o de mesma duração logo antes dele.
- Sem nenhum semestre cadastrado, a visão por semestre responde `ACADEMIC_TERM_NOT_CONFIGURED`.

## Exportação CSV

Em UTF-8 com BOM e separador `;`, para o Excel em português abrir direto. Vem da mais antiga para a mais nova, com cabeçalhos e textos em português. Inclui a justificativa, porque só ADMINs exportam, e as canceladas, a não ser que o filtro as tire.

## Importação CSV

1. O ADMIN escolhe o tipo, baixa o modelo e envia o arquivo (até 10 MB e 5.000 linhas).
2. A API confere cada linha, contra o banco e contra as linhas acima dela, e não grava nada.
3. O app mostra a contagem e os erros por linha e coluna.
4. O ADMIN confirma. Se alguma linha for inválida, nada é gravado. Se a gravação parar no meio, confirmar de novo continua sem duplicar (P18).

| Tipo | Colunas |
| --- | --- |
| `USERS` | `name`, `email`, `role` |
| `COURSES` | `name`, `acronym` |
| `SUBJECTS` | `name` |
| `TIME_SLOTS` | `name`, `shift`, `start_time`, `end_time`, `order` |
| `ACADEMIC_CALENDAR` | `record_type`, `year`, `semester`, `start_date`, `end_date`, `description`, `follows_weekday` |
| `CLASSES` | `course_acronym`, `name`, `year`, `semester` |
| `SUBJECT_OFFERINGS` | `course_acronym`, `class_name`, `class_year`, `subject_name` |
| `TEACHING_SCHEDULES` | `teacher_email`, `course_acronym`, `class_name`, `class_year`, `subject_name`, `weekday`, `shift`, `start_time`, `end_time`, `valid_from`, `valid_until` |
| `LEGACY_SUBSTITUTIONS` | `requester_email`, `course_acronym`, `class_name`, `class_year`, `subject_name`, `date`, `shift`, `time_slots`, `substitution_type`, `substitute_email`, `swap_subject_name`, `swap_date`, `swap_time_slots`, `status`, `justification`, `cancellation_reason` |

- Uma linha cuja chave já existe só atualiza os campos descritivos. A importação nunca desativa nem reativa um cadastro.
- As substituições antigas têm data anterior a hoje e são só `COMPLETED` ou `CANCELLED`. Elas não passam pela verificação de conflitos, não reservam nada e não avisam ninguém (P19).
