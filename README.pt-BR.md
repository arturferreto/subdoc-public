# SubDoc

[English](README.md) | **Português**

Aplicativo Android para docentes organizarem as substituições de aulas de um campus: pedir substituto, ver quem está livre, aceitar ou recusar, trocar aulas com colegas, registrar um afastamento de vários dias e acompanhar tudo em tempo real.

Foi criado por Artur Ferreto como Trabalho de Conclusão de Curso (TCC), para um campus real. O app é em português do Brasil e o código é em inglês. A documentação existe nas duas línguas.

## O que ele faz

- Substituições por colegas livres e trocas de aulas entre docentes da mesma turma
- Candidatos calculados pela grade real, pelo calendário acadêmico e pelo que já está reservado
- Verificação de conflitos que funciona mesmo quando duas pessoas pedem o mesmo docente ao mesmo tempo
- Notificações push, lembretes e aviso aos docentes livres quando uma aula fica sem substituto
- Gestão para a administração: usuários, grade, calendário, dashboard, importação e exportação CSV

## Tecnologias

| Camada | Tecnologia |
| --- | --- |
| App | React Native 0.86, Expo SDK 57, TypeScript (strict), Expo Router |
| API | Spring Boot 4.0, Java 21, arquitetura hexagonal, no Cloud Run |
| Dados | Cloud Firestore, Firebase Authentication (login Google), Firebase Cloud Messaging |
| Rotinas agendadas | Cloud Scheduler |
| Builds | EAS Build: um APK instalado diretamente, sem loja de aplicativos |

## Documentação

| Documento | Leia para |
| --- | --- |
| [Como funciona](docs/pt-BR/how-it-works.md) | Entender o produto, os perfis e o ciclo de uma substituição |
| [Regras de negócio](docs/pt-BR/business-rules.md) | Conhecer as regras, as permissões e as notificações |
| [Arquitetura](docs/pt-BR/architecture.md) | Se localizar no código e entender o login, a concorrência e as rotinas agendadas |
| [Tipos do domínio](docs/pt-BR/domain-types.md) | Consultar um tipo, um status ou um código de erro |
| [Modelo de dados](docs/pt-BR/data-model.md) | Ver as coleções do Firestore, os índices e o tempo de retenção |
| [API](docs/pt-BR/api.md) | Ver as rotas e as convenções. O contrato completo é o [`contracts/openapi.yaml`](contracts/openapi.yaml), em inglês |
| [Desenvolvimento](docs/pt-BR/development.md) | **Rodar na sua máquina** e executar os testes |
| [Produção](docs/pt-BR/production.md) | **Publicar**, atualizar e voltar atrás, como foi feito de verdade |
| [Decisões](docs/pt-BR/decisions.md) | Entender as principais escolhas e os códigos, como M-07, que aparecem no contrato |

Algumas pastas também têm um README próprio, só em inglês: [`app`](app/README.md), [`backend`](backend/README.md), [`app/e2e`](app/e2e/README.md), [`tools/bootstrap-admin`](tools/bootstrap-admin/README.md) e [`tools/emulator-seed`](tools/emulator-seed/README.md).

## Pastas do repositório

```text
app/          App Android (React Native + Expo)
backend/      API (Spring Boot)
firebase/     Security Rules, índices, configuração dos emuladores e testes das Rules
contracts/    Contrato OpenAPI, a fonte da verdade entre o app e a API
tools/        Script de deploy, primeiro ADMIN, dados de teste
docs/         Documentação
.github/      CI
```

## Início rápido

Você precisa do Node 24, do JDK 21, da Firebase CLI e de um celular ou emulador Android. Não precisa de conta na nuvem. Cada bloco roda no seu próprio terminal, a partir da raiz do repositório.

Emuladores:

```bash
cd firebase
firebase emulators:start --only auth,firestore --project demo-subdoc
```

Dados de teste e, depois, a API:

```bash
node tools/emulator-seed/seed-identity.mjs
node tools/emulator-seed/seed-academic.mjs
cd backend
FIRESTORE_EMULATOR_HOST=127.0.0.1:8085 FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099 ./mvnw spring-boot:run
```

App:

```bash
cd app
npm ci
cp .env.example .env.local
cp firebase-demo/google-services.demo.json google-services.json
npm run android
```

Depois, toque em **Entrar no emulador** e use `admin@school.example`. Os detalhes, com os comandos do Windows, estão em [Desenvolvimento](docs/pt-BR/development.md).

## Segurança

Para relatar uma vulnerabilidade, veja o [SECURITY.md](SECURITY.md) (em inglês).

## Licença

Copyright (c) 2026 Artur Ferreto. O código-fonte é distribuído sob a **PolyForm Strict License 1.0.0** (veja o [LICENSE.md](LICENSE.md)): pode ser lido e usado para fins não comerciais, inclusive por instituições de ensino, mas alterar, redistribuir ou usar comercialmente exige a permissão por escrito do autor. Em caso de dúvida, vale o texto em inglês da licença.

As dependências e os arquivos de terceiros incluídos, como o Maven Wrapper, mantêm as próprias licenças. Esta licença não cobre marcas, logotipos nem dados de nenhuma instituição.
