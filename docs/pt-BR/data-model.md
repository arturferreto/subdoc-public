# Modelo de dados (Firestore)

[English](../data-model.md) | **Português**

Firestore Standard, modo nativo, banco `(default)`, em `southamerica-east1`.

## Princípios

- Só a API grava. A única exceção é marcar a própria notificação como lida.
- Os registros de negócio nunca são apagados: os cadastros são desativados (`is_active = false`), e as substituições, canceladas. Só documentos técnicos vencem ou são removidos.
- A substituição guarda uma **cópia** dos nomes e horários da época. Renomear um curso não reescreve o passado.
- Datas de calendário são texto (`YYYY-MM-DD`), horários são texto (`HH:mm`), e só os instantes são `Timestamp`.
- A unicidade vem de ids determinísticos ou de `unique_keys`, já que o Firestore não tem restrição de unicidade.
- Os nomes dos campos são em `snake_case`, como na API.

## Coleções

| Caminho | Id | Conteúdo | Lido direto pelo app |
| --- | --- | --- | --- |
| `users/{id}` | aleatório | Nome, e-mail, perfil, situação, conta do Firebase vinculada, último aceite dos termos | A própria pessoa e os ADMINs |
| `users/{id}/terms_acceptances/{id}` | por aceite | Histórico das versões aceitas | Não |
| `teacher_directory/{user_id}` | o mesmo do usuário | Dados públicos do usuário, para as listas de escolha: `name`, `email`, `photo_url`, `is_active`, `can_substitute`, `has_schedule` | Todo usuário válido |
| `user_authorizations/{email}` | e-mail normalizado | O usuário daquele e-mail. Garante e-mail único e resolve o login | Não |
| `devices/{installation_id}` | instalação | `user_id`, `fcm_token`, `platform`, `app_version` | Não |
| `courses/{id}` | aleatório | `name`, `acronym` | Todo usuário válido |
| `classes/{id}` | aleatório | `course_id`, `course_name`, `name`, `year`, `semester` | Todo usuário válido |
| `subjects/{id}` | aleatório | `name` | Todo usuário válido |
| `subject_offerings/{class}__{subject}` | determinístico | Uma disciplina ofertada a uma turma | Todo usuário válido |
| `time_slots/{id}` | aleatório | `name`, `shift`, `start_time`, `end_time`, `order` | Todo usuário válido |
| `teaching_schedules/{id}` | aleatório | Uma aula semanal: docente, oferta, dia da semana, período, `valid_from`, `valid_until` | Todo usuário válido |
| `academic_terms/{year}_{semester}` | determinístico | `start_date`, `end_date` | Todo usuário válido |
| `calendar_events/{id}` | aleatório | `type`, datas, `description`, `follows_weekday` | Todo usuário válido |
| `substitutions/{id}` | aleatório | O documento central, detalhado abaixo | Todo usuário válido |
| `substitutions/{id}/private/details` | fixo | `justification` e os `reader_ids` dela | Participantes e ADMINs |
| `substitutions/{id}/releases/{id}` | aleatório | Cada recusa ou desistência, com o motivo | Solicitante, quem escreveu e ADMINs |
| `substitutions/{id}/events/{id}` | aleatório | Trilha de auditoria | Não |
| `notifications/{id}` | aleatório, ou fixo nos lembretes | Os avisos da pessoa e o envio do push | Quem recebe |
| `achievements/{user_id}` | o mesmo do usuário | Conquistas desbloqueadas e quais já foram comemoradas | Não (pela API) |
| `achievement_releases/v1` | fixo | Controle da primeira avaliação, sobre o histórico existente | Não |
| `schedule_locks/teacher_{id}_{date}`, `class_{id}_{date}` | determinístico | Intervalos ocupados de um dia | Não |
| `grid_locks/teacher_{id}_{weekday}`, `class_{id}_{weekday}` | determinístico | Põe em fila as mudanças da grade semanal | Não |
| `unique_keys/{key}` | determinístico | Chaves naturais de cursos, disciplinas, turmas e períodos | Não |
| `idempotency_keys/{user}_{key}` | determinístico | Resultado de uma criação, guardado por 24 horas | Não |
| `maintenance_tasks/{id}` | aleatório | Trabalho deixado para depois da gravação | Não |
| `substitute_needed_tasks/{id}` | aleatório | Aulas cujos docentes livres precisam ser avisados | Não |
| `import_jobs/{id}` e `import_jobs/{id}/rows/{n}` | aleatório / linha | Uma importação e cada linha do arquivo | Não |
| `system/admin_stats` | fixo | `active_admin_count`, que protege o último ADMIN | Não |
| `system/health` | fixo | Lido pela verificação de saúde | Não |

Os registros que um ADMIN pode editar também têm `is_active`, `version`, `created_at` e `updated_at`, além de quem criou e quem alterou.

## `substitutions/{id}`

| Grupo | Campos |
| --- | --- |
| Pessoas | `requester_id`, `requester_name`, `substitute_teacher_id`, `substitute_teacher_name`, `created_by_id`, `created_by_name`, `updated_by_id` |
| Aula (cópia da época) | `subject_offering_id`, `course_id`, `course_name`, `course_acronym`, `class_id`, `class_name`, `class_year`, `class_semester`, `subject_id`, `subject_name` |
| Quando | `substitution_date`, `time_slots[]` (id, nome, turno, horários, ordem), `start_time`, `end_time` |
| Modalidade e estado | `substitution_type`, `status`, `version` |
| Declaração | `has_activity_declaration`, `activity_declared_by_id`, `activity_declared_at` |
| Confirmação | `confirmed_by_id`, `confirmed_by_name`, `confirmed_at` |
| Troca | `class_swap`: `swap_teacher_*`, `swap_subject_offering_id`, `swap_course_*`, `swap_class_*`, `swap_subject_*`, `swap_date`, `swap_time_slots[]`, `swap_start_time`, `swap_end_time`. Nulo quando não há lado da troca |
| Afastamento | `leave`: `id`, `start_date`, `end_date`. Nulo numa aula avulsa |
| Revisão | `review_required`, `review_reason_code`, `review_side`, `review_flagged_at` |
| Dependências | `dependents[]` e `has_dependents` (na troca), `relies_on_ids[]` (em quem depende dela) |
| Cancelamento e reabertura | `cancelled_at`, `cancelled_by_*`, `cancellation_reason`, `cancellation_reason_code`, `reopened_at`, `reopened_by_*` |
| Origem | `origin` (`APP` ou `IMPORT`), `import_job_id` |
| Derivados, para as consultas | `participant_ids` (pesquisa por docente), `week_starts` (as segundas-feiras das semanas em que aparece; são duas quando a troca pega duas semanas), `completes_at` (o instante a partir do qual a rotina a conclui) |

A justificativa **não** está neste documento: todo usuário válido pode lê-lo, e as Security Rules não conseguem esconder um só campo.

## `schedule_locks`

Cada entrada diz quem está ocupado, quando e por quê: `substitution_id`, `side`, `role`, `teacher_id`, `requester_id`, `class_id`, `start_time`, `end_time`, `time_slot_id`, `time_slot_name`, `substitution_type`, `subject_offering_id`, `confirmed` e `relies_on_id`. Os papéis estão em [domain-types.md](domain-types.md#lockrole).

O que cada status reserva:

| Status | Solicitante | Turma | Substituto | Lado da troca |
| --- | --- | --- | --- | --- |
| `PENDING_SUBSTITUTE` | Sim | Sim | — | — |
| `WAITING_CONFIRMATION` | Sim | Sim | Sim | Sim |
| `CONFIRMED`, `COMPLETED` | Sim, confirmado | Sim, confirmado | Sim, confirmado | Sim, confirmado |
| `CANCELLED` | — | — | — | — |

## Retenção (TTL)

O Firestore apaga um documento algum tempo depois do `expires_at` dele:

| Coleção | Guardada por |
| --- | --- |
| `notifications` | 12 meses |
| `import_jobs` e as suas `rows` | 30 dias |
| `idempotency_keys` | 24 horas |
| `maintenance_tasks` | 12 meses depois da criação, se já concluída |

Substituições, cadastros e eventos são mantidos.

## Índices

O `firebase/firestore.indexes.json` tem os 15 índices compostos (a maioria para os filtros do histórico), as 5 políticas de TTL e 7 isenções de índice, para textos longos e listas internas que ninguém pesquisa. Uma consulta nova que precise de índice falha na nuvem até ele ser publicado, mas **funciona no emulador**. Publique os índices antes do código que os usa.

## Security Rules

O `firebase/firestore.rules` parte de "negar tudo". Um *usuário válido* tem conta Google verificada, a claim `app_user_id`, um documento ativo em `users`, e a mesma conta do Firebase e o mesmo e-mail que estão nesse documento. Os testes ficam em `firebase/rules-tests`.
