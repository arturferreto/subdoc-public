# Tipos do domínio

[English](../domain-types.md) | **Português**

Todos os valores enumerados do sistema e o que significam. O contrato (`contracts/openapi.yaml`) é a fonte da verdade dos valores que a API expõe.

## Pessoas

### Role

| Valor | Significado |
| --- | --- |
| `TEACHER` | Docente: age sobre as próprias aulas |
| `ADMIN` | Administração: mantém os cadastros e age em nome de docentes |

### Os papéis numa substituição

- **Solicitante:** de quem é a aula coberta. Nunca muda depois da criação.
- **Substituto:** quem cobre a aula. Numa troca, é o docente da troca.
- **Criador:** quem registrou. É diferente do solicitante quando um ADMIN registra em nome dele.
- **Participantes:** o solicitante e o substituto. Podem ler a justificativa.
- **`can_substitute`:** um TEACHER ativo, ou um ADMIN ativo com aulas na grade.

## Cadastros acadêmicos

| Tipo | Significado | Chave natural |
| --- | --- | --- |
| Course | Curso do campus | Sigla |
| Class | Turma de um curso | Curso + nome + ano |
| Subject | Disciplina | Nome |
| Subject offering | Disciplina ofertada a uma turma | Turma + disciplina |
| Time slot | Período do dia | Turno + início + fim |
| Teaching schedule | Aula semanal de um docente | Docente + oferta + dia da semana + período + `valid_from` (na importação) |
| Academic term | Um dos dois semestres do ano | Ano + semestre |
| Calendar event | Feriado, recesso ou sábado letivo | Tipo + datas (na importação) |

### Shift

`MORNING` (manhã), `AFTERNOON` (tarde), `EVENING` (noite).

### CalendarEventType

| Valor | Efeito nas aulas |
| --- | --- |
| `HOLIDAY` | Feriado: sem aulas nessas datas |
| `RECESS` | Recesso: sem aulas nessas datas |
| `SCHOOL_SATURDAY` | Sábado letivo: segue a grade do dia da semana em `follows_weekday` |

### RecordKind

Os cadastros cuja desativação pode afetar substituições: `COURSE`, `SCHOOL_CLASS`, `SUBJECT`, `SUBJECT_OFFERING`, `TIME_SLOT`, `TEACHING_SCHEDULE`.

## Substituições

### SubstitutionType

| Valor | Significado |
| --- | --- |
| `ACTIVITY_APPLICATION` | Aplicação de atividades: o substituto aplica o que o solicitante deixou |
| `CLASS_SWAP` | Troca de aulas entre dois docentes da mesma turma |

### SubstitutionStatus

| Valor | No app | Significado |
| --- | --- | --- |
| `PENDING_SUBSTITUTE` | Aguardando substituto | Ninguém foi indicado |
| `WAITING_CONFIRMATION` | Aguardando confirmação | Alguém foi indicado e ainda não respondeu |
| `CONFIRMED` | Confirmada | Aceita |
| `COMPLETED` | Concluída | A última aula terminou |
| `CANCELLED` | Cancelada | Cancelada. Pode ser reaberta |

### SubstitutionEventType

A trilha de auditoria em `substitutions/{id}/events`:

| Valor | Quando |
| --- | --- |
| `CREATED` | Registro |
| `UPDATED` | Mudança de aula, data, períodos, modalidade ou troca |
| `SUBSTITUTE_CHANGED` | Substituto definido, trocado ou removido |
| `SUBSTITUTE_ACCEPTED`, `SUBSTITUTE_DECLINED` | Resposta da pessoa, ou de um ADMIN em nome dela |
| `SUBSTITUTE_WITHDRAWN` | Desistência depois do aceite |
| `SUBSTITUTE_VOLUNTEERED` | Aula assumida pelo "Posso substituir" |
| `RECONFIRMATION_REQUIRED` | Uma confirmada mudou e precisa de novo aceite |
| `JUSTIFICATION_UPDATED` | Justificativa alterada |
| `CANCELLED`, `REOPENED`, `COMPLETED` | Mudanças de estado |
| `REVIEW_REQUIRED`, `REVIEW_RESOLVED` | Selo de revisão posto ou retirado |

### ScheduleSide

`MAIN` é a aula original, e `SWAP` é a aula devolvida numa troca.

### LockRole

| Valor | De quem é o horário, e por quê |
| --- | --- |
| `REQUESTER` | Do solicitante, ausente da própria aula |
| `SUBSTITUTE` | Do substituto, que cobre a aula |
| `SWAP_REQUESTER` | Do solicitante, que dá a aula dele na data da troca |
| `SWAP_ABSENT` | Do docente da troca, liberado da aula que mudou de lugar |
| `CLASS` | Da turma |

### Release.Kind

Por que o substituto saiu: `DECLINED` (recusou, antes de aceitar) ou `WITHDRAWN` (desistiu, depois de aceitar).

### ConflictCode

| Valor | Significado |
| --- | --- |
| `REQUESTER_IS_SUBSTITUTE` | Solicitante e substituto são a mesma pessoa |
| `REQUESTER_SCHEDULE_CONFLICT` | O solicitante está em outra substituição nesse horário |
| `SUBSTITUTE_SCHEDULE_CONFLICT` | O substituto está em outra substituição nesse horário |
| `SUBSTITUTE_REGULAR_CLASS_CONFLICT` | Quem daria a aula tem aula normal nesse horário |
| `CLASS_SCHEDULE_CONFLICT` | A turma está na substituição de outro docente nesse horário |
| `DUPLICATE_SUBSTITUTION` | O mesmo solicitante já tem uma para essa turma e horário |
| `DEPENDENT_SUBSTITUTION` | Outra substituição depende desta troca |

### ReviewReasonCode

Os seis primeiros códigos acima e mais:

| Valor | Significado |
| --- | --- |
| `LESSON_NOT_IN_REQUESTER_SCHEDULE` | A aula saiu da grade do solicitante |
| `SWAP_LESSON_NOT_IN_SCHEDULE` | A aula da troca saiu da grade do docente da troca |
| `NON_SCHOOL_DAY` | A data virou um dia sem aula |
| `INACTIVE_REFERENCE` | Um cadastro usado por ela, como um curso ou um período, foi desativado |
| `DEPENDENCY_LOST` | A troca de que ela dependia foi desfeita por uma desativação |
| `PARTICIPANT_DEACTIVATED` | Um participante da troca foi desativado depois da primeira aula |

## Afastamentos (leaves)

O afastamento não tem documento próprio: é o `leave` (id e período) que as substituições dele compartilham.

| Tipo | Valores | Significado |
| --- | --- | --- |
| `LeaveLessonOutcome` | `DONE`, `SKIPPED`, `FAILED` | Resultado de cada aula numa ação em grupo: feita, pulada ou com falha |
| `LeaveLessonDrop` | `SUBSTITUTE`, `SWAP` | O que ficou de fora para a aula ainda poder ser registrada |

## Notificações

`NotificationType` tem 20 valores. Quem recebe cada um, e quando, está em [business-rules.md](business-rules.md#notificações).

| Grupo | Valores |
| --- | --- |
| Pedido e resposta | `SUBSTITUTE_REQUESTED`, `SUBSTITUTE_ACCEPTED`, `SUBSTITUTE_DECLINED`, `SUBSTITUTE_WITHDRAWN`, `SUBSTITUTE_REMOVED`, `ACTED_ON_YOUR_BEHALF` |
| Mudanças | `SUBSTITUTION_CREATED_FOR_YOU`, `SUBSTITUTION_UPDATED`, `SUBSTITUTION_CANCELLED`, `SUBSTITUTION_AUTO_CANCELLED`, `SUBSTITUTION_REOPENED`, `REVIEW_REQUIRED` |
| Para os ADMINs | `ADMIN_NEW_SUBSTITUTION`, `ADMIN_PENDING_SUBSTITUTE` |
| "Posso substituir" | `SUBSTITUTE_NEEDED`, `SUBSTITUTE_VOLUNTEERED` |
| Lembretes | `DAILY_REMINDER`, `SUBSTITUTION_STARTING_SOON` |
| Conquistas | `ACHIEVEMENT_UNLOCKED`, `LEVEL_UP` |

`PushStatus`: `PENDING` (a enviar ou a tentar de novo), `SENT` (enviado), `FAILED` (o sistema parou de tentar), `SKIPPED` (não há para onde enviar).

## Conquistas

### AchievementLevel

Pela quantidade de períodos assumidos: `BRONZE` 5, `SILVER` 10, `GOLD` 25, `DIAMOND` 50.

### AchievementCode

| Valor | No app | Como se desbloqueia |
| --- | --- | --- |
| `FIRST_SUBSTITUTION` | Primeira substituição | Assumir a primeira aula |
| `FIRST_SWAP` | Primeira troca de aula | Concluir a primeira troca |
| `LEVEL_BRONZE`, `LEVEL_SILVER`, `LEVEL_GOLD`, `LEVEL_DIAMOND` | Nível Bronze, Prata, Ouro e Diamante | Chegar ao nível |
| `LIFESAVER` | Salva-vidas | Assumir uma aula que estava sem substituto |
| `LAST_MINUTE` | Em cima da hora | Aceitar no próprio dia da aula |
| `QUICK_RESPONSE` | Resposta rápida | Aceitar menos de 1 hora depois do pedido |
| `SUPPORT_NETWORK` | Rede de apoio | Substituir 5 colegas diferentes |
| `MULTI_COURSE` | Multicurso | Substituir em 3 cursos diferentes |
| `ALL_SHIFTS` | Todos os turnos | Substituir nos três turnos |
| `SATURDAY_CLASS` | Sábado letivo | Substituir num sábado letivo |
| `PLANNER` | Planejador(a) | Pedir substituto com 7 dias ou mais de antecedência |

## Importações

### ImportType

`USERS`, `COURSES`, `SUBJECTS`, `TIME_SLOTS`, `ACADEMIC_CALENDAR`, `CLASSES`, `SUBJECT_OFFERINGS`, `TEACHING_SCHEDULES`, `LEGACY_SUBSTITUTIONS`. Essa também é uma ordem segura para importar, já que os últimos se referem aos primeiros.

### ImportJob.Status

| Valor | Significado |
| --- | --- |
| `VALIDATED` | Todas as linhas foram conferidas, e nada foi gravado |
| `CONFIRMED` | Em gravação |
| `COMPLETED` | Gravada |
| `FAILED` | Parou no meio. Confirmar de novo continua de onde parou |

Cada linha tem uma ação: `CREATE` (criar), `UPDATE` (atualizar) ou `SKIP` (nada a mudar).

## Trabalho em segundo plano

| Tipo | Valores |
| --- | --- |
| Tipo da `MaintenanceTask` | `REVALIDATE`, `DEACTIVATION_CASCADE` |
| Status da `MaintenanceTask` | `PENDING`, `DONE` |

## Erros

### ProblemCode

| HTTP | Códigos |
| --- | --- |
| 400 | `VALIDATION_ERROR` |
| 401 | `UNAUTHENTICATED` |
| 403 | `EMAIL_DOMAIN_NOT_ALLOWED`, `USER_NOT_AUTHORIZED`, `USER_INACTIVE`, `FORBIDDEN`, `FORBIDDEN_REQUESTER`, `JUSTIFICATION_OWNER_ONLY`, `SUBSTITUTION_COMPLETED`, `NOT_DESIGNATED_SUBSTITUTE` |
| 404 | `NOT_FOUND` |
| 409 | `SCHEDULE_CONFLICT`, `INVALID_STATUS_TRANSITION`, `LAST_ADMIN`, `EMAIL_ALREADY_AUTHORIZED`, `ACCOUNT_LINK_CONFLICT`, `DUPLICATE_RESOURCE`, `INACTIVE_REFERENCE`, `TEACHING_SCHEDULE_CONFLICT`, `ACADEMIC_TERM_CONFLICT`, `IMPORT_HAS_ERRORS`, `DEPENDENT_SUBSTITUTION_EXISTS` |
| 412 | `VERSION_MISMATCH` |
| 413 | `PAYLOAD_TOO_LARGE` |
| 422 | `IDEMPOTENCY_KEY_REUSED`, `DATE_IN_PAST`, `NON_SCHOOL_DAY`, `LESSON_NOT_IN_REQUESTER_SCHEDULE`, `REQUESTER_NOT_ELIGIBLE`, `SUBSTITUTE_NOT_ELIGIBLE`, `SWAP_RULE_VIOLATION`, `ACADEMIC_TERM_NOT_CONFIGURED`, `WITHDRAWAL_DEADLINE_PASSED` |
| 426 | `APP_VERSION_UNSUPPORTED` |
| 428 | `PRECONDITION_REQUIRED` |
| 429 | `RATE_LIMITED` |
| 500 | `INTERNAL_ERROR` |
| 503 | `SERVICE_UNAVAILABLE` |

### FieldErrorCode

Códigos de `errors[]`, em que cada item aponta para um campo: `REQUIRED`, `MAX_LENGTH`, `INVALID_FORMAT`, `INVALID_VALUE`, `UNKNOWN_FIELD`, `DUPLICATE_TIME_SLOT`, `ACTIVITY_DECLARATION_REQUIRED`, `INVALID_EMAIL_DOMAIN`, `START_NOT_BEFORE_END`, `DATE_IN_PAST`, `NON_SCHOOL_DAY`, `LESSON_NOT_IN_REQUESTER_SCHEDULE`, `REQUESTER_NOT_ELIGIBLE`, `SUBSTITUTE_NOT_ELIGIBLE`, `SWAP_DIFFERENT_CLASS`, `SWAP_LESSON_NOT_IN_SCHEDULE`, `SWAP_DATE_TOO_FAR`, `SWAP_TOO_MANY_TIME_SLOTS`, `SWAP_DATE_BEFORE_ORIGINAL`, `SWAP_OVERLAPS_ORIGINAL`, `SCHOOL_SATURDAY_NOT_SATURDAY`, `TERM_DATES_INVALID`.

## Tipos do app

`SubstitutionAction`, em `app/src/domain/policies/substitution.ts`, decide quais botões aparecem: `CANCEL`, `REOPEN`, `VIEW_JUSTIFICATION`, `EDIT`, `EDIT_JUSTIFICATION`, `CHANGE_SUBSTITUTE`, `REMOVE_SUBSTITUTE`, `ACCEPT`, `DECLINE`, `WITHDRAW`, `VOLUNTEER`. Os mesmos casos de teste (`contracts/fixtures/allowed-actions.json`) conferem essa política e a API.

`SessionState`, em `app/src/services/session/types.ts`, decide qual grupo de telas abre: `checking`, `checkFailed`, `offline`, `signedOut`, `denied`, `disabled`, `updateRequired`, `signedIn`.
