# Rodar em desenvolvimento

[English](../development.md) | **Português**

Tudo roda na sua máquina, com a suíte de emuladores do Firebase. Não precisa de conta no Google Cloud, e nada chega a um projeto real.

## O que instalar

| Ferramenta | Versão | Para |
| --- | --- | --- |
| Node | 24 LTS | App, emuladores, scripts |
| JDK | 21, com `JAVA_HOME` apontando para ele | API e emuladores |
| Firebase CLI | `npm install --global firebase-tools` | Emuladores (o CI usa a 15.33.0) |
| Android Studio, ou um celular com depuração USB | Android SDK recente | App |
| Git Bash, no Windows | — | Os scripts `.sh` |

Não precisa instalar o Maven (o repositório traz o wrapper dele) nem o Docker.

Com o emulador Android, os emuladores do Firebase, a API e o Gradle abertos juntos, 16 GB de memória ficam apertados. Usar um celular por USB economiza cerca de 3 GB.

## Portas

| Serviço | Porta |
| --- | --- |
| API | 8080 |
| Emulador do Firestore | 8085 |
| Emulador do Auth | 9099 |
| Interface dos emuladores | 4000 |

## Primeira execução

Use um terminal para cada processo que fica rodando. Cada passo parte da raiz do repositório.

### 1. Emuladores

```bash
cd firebase
firebase emulators:start --only auth,firestore --project demo-subdoc
```

Um id de projeto que começa com `demo-` só existe no emulador.

### 2. Dados de teste

```bash
node tools/emulator-seed/seed-identity.mjs
node tools/emulator-seed/seed-academic.mjs
```

| Usuário | Perfil |
| --- | --- |
| `admin@school.example` | ADMIN, com aulas |
| `teacher@school.example`, `teacher2@school.example` | TEACHER |
| `inactive@school.example` | TEACHER desativado |

O segundo script cria cursos, turmas, disciplinas, períodos, a grade, os semestres e o calendário. As datas dele são de 2026. Se elas já passaram, cadastre semestres e eventos novos no app, como ADMIN.

### 3. API

Git Bash, Linux ou macOS:

```bash
cd backend
export FIRESTORE_EMULATOR_HOST=127.0.0.1:8085
export FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099
./mvnw spring-boot:run
```

PowerShell:

```powershell
cd backend
$env:FIRESTORE_EMULATOR_HOST = "127.0.0.1:8085"
$env:FIREBASE_AUTH_EMULATOR_HOST = "127.0.0.1:9099"
.\mvnw.cmd spring-boot:run
```

Confira com `curl -i http://localhost:8080/v1/health`, que responde 200 com `"firestore":"UP"`.

O perfil padrão, `local`, aceita e-mails de `school.example`, recusa `students.school.example` e só registra os pushes no log, porque não existe emulador para eles.

### 4. App

```bash
cd app
npm ci
cp .env.example .env.local
cp firebase-demo/google-services.demo.json google-services.json
npm run android
```

O `google-services.json` de demonstração tem chaves falsas e aponta para o projeto do emulador. O git ignora os dois arquivos copiados.

O `npm run android` compila e instala o cliente de desenvolvimento, e demora vários minutos na primeira vez. Depois disso, basta `npm start`. O Expo Go não funciona, porque o app usa módulos nativos.

No login, toque em **Entrar no emulador** e use um dos e-mails acima. Esse botão pula a tela do Google e só existe em builds de desenvolvimento e de preview que apontam para um emulador.

### As variáveis do `.env.local`

| Variável | Valor local |
| --- | --- |
| `APP_VARIANT` | `development`. Sem ela, o build é de produção e para por falta de configuração |
| `EXPO_PUBLIC_API_URL` | `http://10.0.2.2:8080` no emulador Android; num celular, o endereço do computador na rede, ou `http://127.0.0.1:8080` com `adb reverse` |
| `EXPO_PUBLIC_FIREBASE_EMULATOR_HOST` | `127.0.0.1` no emulador Android; num celular, o endereço do computador na rede |
| `EXPO_PUBLIC_ALLOWED_EMAIL_DOMAIN` | `school.example` |
| `EXPO_PUBLIC_CAMPUS_NAME` | Qualquer nome, ou vazio para esconder a linha |
| `EXPO_PUBLIC_INSTITUTION_NAME`, `EXPO_PUBLIC_TERMS_CONTACT` | Vazias: os termos usam um texto genérico |
| `EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID` | Vazia: só o login real do Google precisa dela |
| `EXPO_PUBLIC_APK_DOWNLOAD_URL` | Vazia |

Os valores `EXPO_PUBLIC_*` vão para dentro do app, então nunca podem guardar um segredo. A lista completa, com as variáveis de build, está em [`app/README.md`](../../app/README.md#environment-variables).

### Num celular por USB

```bash
adb reverse tcp:8080 tcp:8080
adb reverse tcp:8085 tcp:8085
adb reverse tcp:9099 tcp:9099
```

Com isso, o celular alcança o computador como `127.0.0.1`. O React Native Firebase troca `127.0.0.1` por `10.0.2.2`, que só existe no emulador Android, então crie o `app/firebase.json` **antes** de compilar (o git o ignora):

```json
{ "react-native": { "android_bypass_emulator_url_remap": true } }
```

## Testes

| O quê | Onde | Comando |
| --- | --- | --- |
| API, unitários | `backend/` | `./mvnw test` |
| API, completo (formatação, unitários, integração, cobertura) | `firebase/` | `firebase emulators:exec --only auth,firestore --project demo-subdoc "cd ../backend && ./mvnw -B verify"` |
| Security Rules | `firebase/` | `npm ci --prefix rules-tests` e depois `firebase emulators:exec --only firestore --project demo-subdoc "npm --prefix rules-tests test"` |
| App | `app/` | `npm run typecheck`, `npm run lint`, `npm run format:check`, `npm test` |
| Contrato | raiz | `npx --yes @redocly/cli@1.34.5 lint contracts/openapi.yaml` |
| Ponta a ponta (Maestro, num aparelho) | `app/` | `node e2e/run.mjs`; veja [`app/e2e/README.md`](../../app/e2e/README.md) |

No Windows, o comando completo da API é:

```bat
firebase emulators:exec --only auth,firestore --project demo-subdoc "cd ..\backend && .\mvnw.cmd -B verify"
```

O `emulators:exec` abre os próprios emuladores, então pare os que estiverem rodando, porque as portas são as mesmas. Os testes de integração falham de propósito sem os emuladores, para nunca passarem sem ter rodado.

O CI (`.github/workflows`) roda as mesmas verificações, menos as de ponta a ponta, para cada pasta que mudou.

## Estilo do código

- **API:** google-java-format. O build falha com código sem formatação, e `./mvnw spotless:apply` corrige.
- **App:** ESLint sem avisos e Prettier (`npm run format`). O ESLint também garante as camadas.
- **Sem comentários no código.** Nomes, tipos e testes explicam o que ele faz, e os motivos ficam nestes documentos.
- O código, os commits e o contrato são em inglês. Os textos que a pessoa lê no app são em pt-BR e ficam em `app/src/presentation/i18n` e em `backend/src/main/resources/i18n`.
- Os documentos desta pasta existem em inglês (`docs/`) e em português (`docs/pt-BR/`). Ao mudar um, mude o outro.
- Os commits seguem o [Conventional Commits](https://www.conventionalcommits.org/).

## Problemas comuns

| Sintoma | Causa |
| --- | --- |
| O build do app diz que falta a configuração de produção | `APP_VARIANT=development` não está no `.env.local` |
| O `npm audit fix --force` quebrou o app | Ele tira as ferramentas de build das versões do Expo SDK. Restaure o `package-lock.json` e rode `npm ci` |
| Uma consulta funciona localmente e falha na nuvem | O emulador não exige índices. Acrescente o índice ao `firestore.indexes.json` e publique |
| O APK de release local está sem a URL da API | O pacote veio de um cache antigo. Não defina `CI=1` num build local |
| A API para ao iniciar por falta de credenciais | Faltam as duas variáveis dos emuladores naquele terminal |
| No Windows, o build nativo falha com caminhos longos | Clone perto da raiz do disco; veja também a nota sobre o CMake em `app/e2e/README.md` |
