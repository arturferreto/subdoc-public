# API

[English](../api.md) | **Português**

O contrato completo, com todos os campos e respostas, é o [`contracts/openapi.yaml`](../../contracts/openapi.yaml) (OpenAPI 3.1, em inglês). Esta página é o resumo.

## Convenções

- JSON em `snake_case`. Datas em `YYYY-MM-DD`, horários em `HH:mm`, instantes em RFC 3339.
- `Authorization: Bearer <ID token do Firebase>` em toda rota `/v1`, menos a verificação de saúde. O `POST /v1/session` recebe o token de quem ainda não abriu a sessão; as outras exigem um usuário ativo.
- `If-Match: "<version>"` em todo comando sobre um registro existente, menos os comandos em grupo de um afastamento: o aceite em grupo, por exemplo, manda a versão de cada aula no corpo. Sem o cabeçalho: 428. Com uma versão antiga: 412.
- `Idempotency-Key: <uuid>` em `POST /v1/substitutions` e na confirmação de uma importação (opcional), e em `POST /v1/leaves` (obrigatório). A mesma chave com outro corpo responde 422.
- `PATCH` usa JSON Merge Patch. Um campo desconhecido é recusado.
- O `PATCH` e os comandos devolvem o novo estado do registro.

## Erros

Todo erro é `application/problem+json` (RFC 9457):

```json
{
  "type": "urn:subdoc:problem:schedule-conflict",
  "title": "Conflito de horário",
  "status": 409,
  "code": "SCHEDULE_CONFLICT",
  "detail": "texto técnico em inglês",
  "trace_id": "..."
}
```

- O cliente decide pelo `code`, nunca pelo texto. O catálogo está em [domain-types.md](domain-types.md#erros).
- O `VALIDATION_ERROR` e os erros de regra podem trazer `errors[]`, com `field`, `code` e `message`.
- O `SCHEDULE_CONFLICT` e o `DEPENDENT_SUBSTITUTION_EXISTS` trazem `conflicts[]`, com o que conflita, quando e com quem.

O `APP_VERSION_UNSUPPORTED` (426) está no contrato, e o app tem a tela "Atualização necessária" para ele. O app envia `X-App-Version`, mas a API ainda não confere uma versão mínima, então nunca responde esse erro.

## Rotas

### Plataforma e sessão

| Rota | Quem | O que faz |
| --- | --- | --- |
| `GET /v1/health` | Pública | Estado da API e do Firestore, e a versão do build |
| `POST /v1/session` | Token do Firebase | Abre a sessão: verificações de acesso e vínculo da conta |
| `GET /v1/me` | Usuário | O usuário atual |
| `POST /v1/me/terms-acceptance` | Usuário | Registra a versão dos termos aceita |
| `PUT`, `DELETE /v1/me/devices/{installation_id}` | Usuário | Registra ou remove o celular para o push |
| `GET /v1/me/achievements` | Usuário | As próprias conquistas, nível e progresso |
| `POST /v1/me/achievements/celebrated` | Usuário | Marca conquistas como já mostradas |
| `POST /v1/notifications/read-all` | Usuário | Marca todas as notificações como lidas |

### Substituições

| Rota | O que faz |
| --- | --- |
| `GET /v1/substitutions` | Histórico, pesquisa e filtros, com paginação por cursor |
| `POST /v1/substitutions` | Cria |
| `POST /v1/substitutions/validate` | Confere um rascunho e não grava nada |
| `POST /v1/substitutions/candidates` | Quem poderia substituir, ou trocar, e quem está ocupado |
| `GET /v1/substitutions/{id}` | Detalhe |
| `PATCH /v1/substitutions/{id}` | Edita |
| `PUT`, `DELETE /v1/substitutions/{id}/substitute` | Define, troca ou remove o substituto |
| `PUT /v1/substitutions/{id}/justification` | Edita a justificativa |
| `POST /v1/substitutions/{id}/accept`, `/decline`, `/withdraw`, `/volunteer`, `/cancel`, `/reopen` | Comandos |
| `GET /v1/teachers/{id}/schedule-occurrences` | As aulas reais do docente num período de até 30 dias |

Todo usuário ativo pode chamar essas rotas. Quem pode fazer o quê em cada substituição está em [business-rules.md](business-rules.md#o-que-cada-pessoa-pode-fazer).

### Afastamentos

| Rota | O que faz |
| --- | --- |
| `POST /v1/leaves` | Registra as aulas de um período |
| `POST /v1/leaves/{id}/accept` | Aceita várias aulas |
| `POST /v1/leaves/{id}/cancel` | Cancela as aulas abertas |
| `PUT /v1/leaves/{id}/justification` | Edita a justificativa das aulas abertas |

### Gestão (ADMIN)

| Rota | O que faz |
| --- | --- |
| `POST /v1/users`, `PATCH /v1/users/{id}` | Autoriza e edita usuários |
| `GET /v1/users/{id}/deactivation-impact` | O que a desativação faria |
| `POST /v1/users/{id}/reset-access` | Desvincula a conta do Firebase |
| `POST`, `PATCH` em `/v1/courses`, `/classes`, `/subjects`, `/subject-offerings`, `/time-slots`, `/teaching-schedules`, `/academic-terms`, `/calendar-events` | Cadastros. O app os lê do Firestore |
| `GET /v1/{cadastro}/{id}/deactivation-impact` | Quantas substituições usam o registro (todos, menos semestres e eventos) |
| `GET /v1/dashboard`, `/v1/dashboard/pending` | Indicadores e pendências |
| `GET /v1/exports/substitutions/summary`, `/substitutions.csv` | Contagem e CSV |
| `POST /v1/imports`, `GET /v1/imports/{id}`, `GET .../rows`, `POST .../confirm` | Importação CSV |
| `GET /v1/import-templates/{type}` | Modelo de CSV |

### Rotinas (Cloud Scheduler)

`POST /internal/jobs/tick` e `POST /internal/jobs/daily-reminder`. Veja [architecture.md](architecture.md#rotinas-agendadas).

## Mudar o contrato

1. Edite o `contracts/openapi.yaml`.
2. Rode `npm run gen:api` em `app/` e faça o commit do resultado.
3. Mude o backend. Para um código de erro novo, atualize `ProblemCode` ou `FieldErrorCode` e o título em `messages.properties`. Os testes falham se divergirem do contrato.
4. Publique a API antes do app que precisa dela.

Os APKs instalados não se atualizam sozinhos, então uma mudança não pode quebrar os antigos: acrescente campos opcionais e não remova nem renomeie. O app ignora um tipo de notificação que não conhece.
