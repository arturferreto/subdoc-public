# Publicar em produção

[English](../production.md) | **Português**

É assim que o ambiente de produção real foi montado, atualizado e testado. Os valores em `<...>` dependem de cada instalação: nenhum domínio, e-mail, número de projeto ou chave está escrito neste repositório.

## O que é a produção

| Parte | Onde |
| --- | --- |
| API | Um serviço do Cloud Run, `subdoc-api`, em `southamerica-east1` |
| Dados | Firestore Standard, modo nativo, em `southamerica-east1` |
| Login | Firebase Authentication, só com Google |
| Push | Firebase Cloud Messaging |
| Rotinas | Dois jobs do Cloud Scheduler |
| App | Um APK assinado, gerado no EAS e instalado diretamente. Não está em nenhuma loja, e não há versão iOS |

São dois projetos separados no Google Cloud, **dev** e **prod**, com a mesma montagem. Cada passo foi feito primeiro no dev, que só tem dados fictícios.

Os deploys são manuais, feitos da máquina do dono do projeto. O CI testa, mas não publica nada, então não existe credencial da nuvem no GitHub.

### O que você precisa ter

- Uma conta do Google Cloud com faturamento, o papel de proprietário do projeto e, de preferência, a organização Google Workspace da instituição, para a tela de consentimento do login poder ser interna.
- `gcloud` e `firebase` com login de proprietário, uma conta no [Expo](https://expo.dev) e `npm i -g eas-cli`.
- Git Bash no Windows, para os scripts `.sh`.

Os comandos abaixo usam:

```bash
PROJECT=<id do projeto de produção>
REGION=southamerica-east1
```

## Primeiro deploy

Cada passo precisa dos anteriores. Cada bloco de comandos parte da raiz do repositório.

### 1. Projeto, faturamento e APIs

```bash
gcloud projects create "${PROJECT}" --organization <id da organização>
gcloud billing projects link "${PROJECT}" --billing-account <id da conta de faturamento>
gcloud services enable firestore.googleapis.com run.googleapis.com cloudbuild.googleapis.com \
  artifactregistry.googleapis.com cloudscheduler.googleapis.com iam.googleapis.com \
  fcm.googleapis.com billingbudgets.googleapis.com --project "${PROJECT}"
```

Depois, crie um orçamento com alertas em 50%, 90% e 100% (console: Faturamento, Orçamentos e alertas). O alerta avisa, mas não interrompe o gasto.

### 2. Firestore

```bash
gcloud firestore databases create --project "${PROJECT}" --location "${REGION}" --delete-protection
```

**A localização nunca mais pode ser mudada.**

### 3. Contas de serviço

| Conta | Para quê | Papéis |
| --- | --- | --- |
| `subdoc-api` | Executa a API | `roles/datastore.user`, `roles/firebaseauth.admin`, `roles/firebasecloudmessaging.admin` |
| `subdoc-build` | Gera a imagem | `roles/run.builder` |
| `scheduler-invoker` | Assina as chamadas das rotinas | Nenhum |

```bash
for account in subdoc-api subdoc-build scheduler-invoker; do
  gcloud iam service-accounts create "${account}" --project "${PROJECT}"
done

grant() {
  gcloud projects add-iam-policy-binding "${PROJECT}" --condition None \
    --member "serviceAccount:$1@${PROJECT}.iam.gserviceaccount.com" --role "$2"
}
grant subdoc-api roles/datastore.user
grant subdoc-api roles/firebaseauth.admin
grant subdoc-api roles/firebasecloudmessaging.admin
grant subdoc-build roles/run.builder
```

Nenhuma chave é criada para elas. Também retiramos o papel de Editor que o Google dá à conta padrão do Compute Engine, porque nada aqui usa essa conta.

### 4. Chave de assinatura do app

O login do Google precisa da impressão digital da chave que assina o APK, por isso a chave vem antes do Firebase:

```bash
cd app
eas credentials -p android
```

Escolha o perfil `production` e "Set up a new keystore". O menu mostra o SHA-1 e o SHA-256. Se ele parar porque a configuração de produção está incompleta, veja o [README do app](../../app/README.md#production-build-guard).

### 5. Firebase

No [console do Firebase](https://console.firebase.google.com):

1. Adicione o Firebase ao projeto.
2. Authentication → Método de login → ative só o **Google**.
3. Registre o app Android `com.arturferreto.subdoc` com o SHA-1 e o SHA-256 do passo 4.
4. Baixe o `google-services.json`. Ele nunca vai para o git.
5. Copie o client id **web** do provedor Google, para o passo 10.

### 6. Rules, índices e TTL

```bash
cd firebase
firebase deploy --only firestore:rules,firestore:indexes --project "${PROJECT}"
gcloud firestore indexes composite list --project "${PROJECT}"
gcloud firestore fields ttls list --project "${PROJECT}"
```

Espere todos os índices ficarem `READY`. Leva alguns minutos.

### 7. API

```bash
GCP_PROJECT_ID="${PROJECT}" MIN_INSTANCES=1 \
ALLOWED_EMAIL_DOMAINS=<domínio dos docentes> \
BLOCKED_EMAIL_DOMAINS=<domínio dos estudantes> \
ALLOWED_EMAILS=<e-mail avulso>[,<e-mail avulso>] \
tools/scripts/deploy.sh
```

O script envia o código ao Cloud Build, que gera a imagem do `backend/Dockerfile`, e a publica no Cloud Run com 512 MiB, no máximo 3 instâncias e reforço de CPU na inicialização. O serviço é público porque a própria API confere cada token.

O `ALLOWED_EMAILS` existe porque o primeiro ADMIN não tinha e-mail do domínio dos docentes. Deixe de fora se não precisar. Um deploy posterior sem ele mantém a lista que o serviço já tem.

```bash
URL=$(gcloud run services describe subdoc-api --region "${REGION}" --project "${PROJECT}" \
  --format 'value(status.url)')
curl -i "${URL}/v1/health"
curl -i "${URL}/v1/me"
```

O primeiro precisa responder 200, e o segundo, 401.

### 8. Rotinas agendadas

```bash
INVOKER=scheduler-invoker@${PROJECT}.iam.gserviceaccount.com

gcloud run services update subdoc-api --region "${REGION}" --project "${PROJECT}" \
  --update-env-vars "APP_JOBS_AUDIENCE=${URL},APP_JOBS_INVOKER_EMAIL=${INVOKER}"

for job in "tick|*/15 * * * *" "daily-reminder|30 6 * * *"; do
  gcloud scheduler jobs create http "subdoc-${job%%|*}" --project "${PROJECT}" --location "${REGION}" \
    --schedule "${job#*|}" --time-zone America/Sao_Paulo --attempt-deadline 180s \
    --max-retry-attempts 3 --min-backoff 60s \
    --uri "${URL}/internal/jobs/${job%%|*}" --http-method POST \
    --oidc-service-account-email "${INVOKER}" --oidc-token-audience "${URL}"
done

gcloud scheduler jobs run subdoc-tick --location "${REGION}" --project "${PROJECT}"
```

Depois, confira se o tick respondeu 200. Sem as duas variáveis, toda chamada é recusada, sem nenhum outro sinal:

```bash
gcloud logging read 'resource.type="cloud_run_revision" AND httpRequest.requestUrl:"/internal/jobs/tick"' \
  --project "${PROJECT}" --limit 1 --format 'value(timestamp, httpRequest.status)'
```

### 9. Primeiro ADMIN

```bash
GCP_PROJECT_ID="${PROJECT}" \
ALLOWED_EMAIL_DOMAINS=<domínio dos docentes> \
ALLOWED_EMAILS=<a mesma lista do serviço> \
BOOTSTRAP_ADMIN_EMAIL=<e-mail> BOOTSTRAP_ADMIN_NAME="<nome>" \
tools/bootstrap-admin/bootstrap-admin.sh
```

Ele roda uma vez, como um job temporário do Cloud Run que é apagado no final, e não faz nada se já houver um ADMIN ativo. Essa pessoa autoriza todas as outras pelo app.

### 10. App

Configure o ambiente `production` do EAS, a partir de `app/`:

```bash
eas env:set --environment production --name EXPO_PUBLIC_API_URL --value "${URL}" --visibility plaintext
eas env:set --environment production --name GOOGLE_SERVICES_JSON --type file --value <caminho>/google-services.json --visibility secret
eas env:set --environment production --name EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID --value <client id web> --visibility plaintext
eas env:set --environment production --name EXPO_PUBLIC_ALLOWED_EMAIL_DOMAIN --value <domínio dos docentes> --visibility plaintext
eas env:set --environment production --name EXPO_PUBLIC_CAMPUS_NAME --value "<campus>" --visibility plaintext
eas env:set --environment production --name EXPO_PUBLIC_INSTITUTION_NAME --value "<instituição>" --visibility plaintext
eas env:set --environment production --name EXPO_PUBLIC_TERMS_CONTACT --value "<contato>" --visibility plaintext
```

Depois, gere o APK:

```bash
eas build --profile production --platform android
```

O EAS compila e assina o APK, e aumenta o código da versão sozinho. O link do build vence depois de alguns dias, então guarde uma cópia do arquivo.

- **Faça backup da keystore:** `eas credentials` → Android → production → Download. Sem ela, ninguém consegue atualizar o app já instalado.
- **Marca da instituição (opcional):** o app tem um visual neutro. O logotipo e os ícones de uma instituição, quando ela autoriza, entram só na hora do build, por arquivos secretos do EAS, e nunca ficam neste repositório. O EAS limita um arquivo secreto a 32 KiB, então o nosso pacote foi dividido em partes de 24.000 bytes. Veja [Institution brand](../../app/README.md#institution-brand).
- **Um fork** precisa usar o próprio nome de pacote e o próprio id de projeto do EAS (`app/app.json`). Antes, confira o que a [licença](../../LICENSE.md) permite.

### 11. Dados

Os dados do campus foram importados por CSV no app (Gestão → Importar), na ordem do [ImportType](domain-types.md#importtype). Os modelos de planilha vêm do próprio app, e arquivos com nomes reais nunca vão para o git.

Antes disso, fizemos uma importação de teste na produção, com uma cópia de todos os documentos salva antes, e depois restauramos aquele estado.

### 12. Teste final

1. O ADMIN entra, aceita os termos e cadastra um curso.
2. Um docente entra e pede uma substituição.
3. O substituto recebe o push e aceita.
4. Depois da aula, o tick seguinte conclui a substituição.

## Atualizar

Usamos um script particular para as atualizações, sempre primeiro no dev e depois no prod. Ele é específico da nossa máquina e dos nossos projetos, por isso não está aqui, mas os passos dele são estes. Execute um de cada vez e pare em qualquer dúvida.

Defina `PROJECT` de propósito em cada sessão. Nosso script **não tem projeto padrão**, porque um padrão errado uma vez publicou as Rules no ambiente errado.

1. **Olhe.** Anote o que está rodando, para poder voltar atrás, e o estado das variáveis:

   ```bash
   gcloud run services describe subdoc-api --region "${REGION}" --project "${PROJECT}" \
     --format 'yaml(status.traffic, spec.template.spec.containers[0].env)'
   ```

   Salve também uma cópia das Rules publicadas (console do Firebase → Firestore → Regras, que também guarda o histórico).

2. **Índices primeiro**, e espere o `READY`. Código novo sem o índice dele falha:

   ```bash
   cd firebase && firebase deploy --only firestore:indexes --project "${PROJECT}"
   ```

   Se ele oferecer para apagar um índice que só existe na nuvem, responda não, a menos que tenha certeza. Ligar uma política de TTL nova apaga de vez todos os documentos já vencidos, então confira-os antes.

3. **Rules**, se mudaram:

   ```bash
   firebase deploy --only firestore:rules --project "${PROJECT}"
   ```

4. **API**, a partir de uma cópia limpa do mesmo commit testado no dev. Esta forma muda só a imagem: as variáveis, as contas e a escala ficam como estão.

   ```bash
   gcloud run deploy subdoc-api --source backend --region "${REGION}" --project "${PROJECT}" \
     --service-account "subdoc-api@${PROJECT}.iam.gserviceaccount.com" \
     --build-service-account "projects/${PROJECT}/serviceAccounts/subdoc-build@${PROJECT}.iam.gserviceaccount.com"
   ```

   O `deploy.sh` também funciona, mas ele define de novo os domínios e o `MIN_INSTANCES`, então passe os mesmos valores de antes.

5. **Confira:**

   | Verificação | Esperado |
   | --- | --- |
   | `GET /v1/health` | 200 |
   | `GET /v1/me` sem token | 401 |
   | `POST /internal/jobs/tick` sem token | 401 |
   | Variáveis, conta de serviço e escala | Iguais a antes |
   | Índices e TTL | Todos prontos |
   | Os dois jobs do Scheduler | Ativos |
   | Próximo tick, no log do passo 8 acima | 200 |

6. **App**, só depois da API: um recurso novo do app precisa da API que o atende. Gere o APK e distribua.

7. **Chaves de recurso** por último. O "Posso substituir" só foi ligado quando o APK 1.1.0 já estava distribuído:

   ```bash
   gcloud run services update subdoc-api --region "${REGION}" --project "${PROJECT}" \
     --update-env-vars APP_VOLUNTEER_BROADCAST_ENABLED=true
   ```

## Voltar atrás

```bash
gcloud run services update-traffic subdoc-api --region "${REGION}" --project "${PROJECT}" \
  --to-revisions <revisão anterior>=100
```

Mais tarde, com a correção publicada, mande o tráfego de volta para a mais nova com `--to-latest`. Só publique de novo as Rules antigas se elas tiverem mudado. Os índices podem ficar.

Antes de voltar atrás, conheça os limites. Uma revisão lê os valores enumerados pelo nome e falha num que não conhece:

- Procure em `notifications` documentos com `delivery.push_status = PENDING` de um tipo que a revisão antiga não tem. Um só já quebra o tick dela. Espere o próximo tick enviá-los.
- Não volte para uma revisão anterior ao aceite dos termos: sem ele, o app atual não passa daquela tela.

Um APK não pode ser trocado por um mais antigo. Gere um novo, com a correção e um código de versão maior.

## Custos

- Com uma instância sempre ligada (`min-instances=1`), a estimativa era de US$ 10 a 16 por mês, quase tudo da instância.
- Com `min-instances=0`, a estimativa é de menos de US$ 1 por mês para um campus. O preço é a partida a frio: a primeira requisição depois de um tempo parado levou cerca de 10 segundos. As telas que leem do Firestore não são afetadas.

Começamos com a primeira opção e mudamos para a segunda:

```bash
gcloud run services update subdoc-api --region "${REGION}" --project "${PROJECT}" --min-instances 0
```

Cada deploy deixa uma imagem guardada. Uma política de limpeza no Artifact Registry mantém as 5 mais novas e apaga as que têm mais de 7 dias:

```json
[
  { "name": "keep-newest", "action": { "type": "Keep" }, "mostRecentVersions": { "keepCount": 5 } },
  { "name": "delete-old", "action": { "type": "Delete" }, "condition": { "olderThan": "7d" } }
]
```

```bash
gcloud artifacts repositories set-cleanup-policies cloud-run-source-deploy \
  --location "${REGION}" --project "${PROJECT}" --policy <arquivo>.json --no-dry-run
```

## Variáveis da API em produção

| Variável | Valor |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `GOOGLE_CLOUD_PROJECT` | O id do projeto |
| `APP_AUTH_ALLOWED_EMAIL_DOMAINS` | Domínios que podem entrar. Obrigatória |
| `APP_AUTH_BLOCKED_EMAIL_DOMAINS` | Domínios recusados explicitamente |
| `APP_AUTH_ALLOWED_EMAILS` | E-mails avulsos permitidos, seja qual for o domínio |
| `APP_JOBS_AUDIENCE` | A URL do serviço |
| `APP_JOBS_INVOKER_EMAIL` | A conta `scheduler-invoker` |
| `APP_VOLUNTEER_BROADCAST_ENABLED` | `true` para ligar o "Posso substituir". O padrão é `false` |

Nenhuma delas é segredo, mas os e-mails são dados pessoais: deixe-os fora do repositório.
