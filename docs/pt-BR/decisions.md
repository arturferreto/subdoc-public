# Decisões

[English](../decisions.md) | **Português**

## As principais escolhas e os motivos

| Escolha | Por quê |
| --- | --- |
| O app lê o Firestore diretamente e grava pela API | As telas se atualizam em tempo real e continuam úteis quando a conexão cai, e as regras ficam num lugar só, que pode ser testado |
| Transações com documentos de reserva por pessoa e dia | O Firestore não tem restrição de unicidade, e duas pessoas podem pedir o mesmo docente ao mesmo tempo |
| Conflitos por intervalo de horário, e não por período | Os cursos têm períodos diferentes, que se sobrepõem |
| Nomes e horários copiados em cada substituição | O histórico precisa mostrar o que valia na época |
| A justificativa num documento separado | Ela pode ter assuntos pessoais, e as Security Rules não conseguem esconder um só campo |
| Um só contrato, com tipos gerados para o app | App e API não conseguem divergir sem um teste falhar |
| Só push, sem e-mail | Um canal bastava, com menos coisas para manter |
| APK instalado diretamente, sem lojas | O app atende um campus, e o projeto tinha prazo |
| Uma rotina de 15 minutos em vez de horários exatos | É simples, pode ser repetida sem risco e quase não custa. O preço é um atraso de até 15 minutos |
| Cloud Run sem instância sempre ligada | O custo caiu para quase zero. O preço é uma primeira requisição lenta depois de um tempo parado |
| Testes de integração nos emuladores, sem Docker | O mesmo comando funciona no Windows e no CI |
| Nenhuma marca, domínio ou nome de instituição no repositório | Eles pertencem à instituição. Entram por configuração, na hora do build e do deploy |

## Limites conhecidos

- A API ainda não exige uma versão mínima do app. O contrato e o app já estão prontos para isso.
- O limite de 60 escritas por minuto é contado por instância, e não no total.
- O App Check não é usado. Um APK fora do Google Play não combina bem com o Play Integrity.
- O período de um afastamento não pode ser mudado depois do registro.
- O emulador não reproduz como o Firestore real trata a disputa entre transações. Por isso, as corridas também foram testadas no projeto dev (`DevProbe`, em [`backend/README.md`](../../backend/README.md#probes-on-dev)).
- Só celulares e só tema claro. As configurações de iOS nunca foram compiladas nem testadas.

## Códigos usados no contrato e nas mensagens

O projeto foi desenhado em documentos particulares, em que cada regra ganhou um código. O contrato, algumas mensagens de erro, alguns nomes de teste e os READMEs ainda os citam, para que uma regra possa ser rastreada. Aqui está o que eles significam. Um código escrito como `§19` é uma seção do escopo original, e você não precisa dela para entender o texto em volta.

### Regras aprovadas pelo responsável pelo produto

| Código | Regra |
| --- | --- |
| M-01 | Não há registro em data passada; as antigas só entram pela importação |
| M-02 | A justificativa é restrita aos participantes e aos ADMINs |
| M-03 | A troca é só entre docentes da mesma turma |
| M-04 | Uma substituição cancelada pode ser reaberta |
| M-05 | A recusa exige motivo, o substituto pode desistir, e um ADMIN pode responder em nome dele |
| M-06 | Uma concluída que um ADMIN edita pede novo aceite |
| M-07 | Quem pode ser substituto |
| M-08 | A aula precisa vir da grade do solicitante; o solicitante e os e-mails não podem ser trocados |
| M-09 | Calendário acadêmico e semestres mantidos pelo ADMIN |
| M-10 | Importação CSV |
| M-11 | Sem sobreposição na grade |
| M-12 | "Revisão necessária" quando a grade muda |
| M-13 | O que acontece quando um usuário é desativado |
| P18, P19 | A importação é tudo ou nada; as substituições antigas são só concluídas ou canceladas |
| P31 | A desistência é possível até começar o primeiro período |
| P33 | O selo de revisão sai sozinho e não impede a conclusão |
| P34 | Feriado e recesso bloqueiam; o sábado letivo segue o dia da semana escolhido |
| P35 | Quem lê cada motivo |
| P36 | A grade do solicitante também limita o ADMIN que age em nome dele |
| P37 | A aula da troca precisa estar na grade do docente da troca |
| P38 | A reabertura deixa de fora um substituto que não pode mais |
| P39 | A desativação não mexe em aulas que já começaram |
| P40 | Desativar um cadastro marca as substituições que o usam |
| P41 | Uma troca da qual outras dependem não pode ser desfeita |
| P42, P43 | Uma troca libera a aula que mudou de lugar e acrescenta a recebida |
| P44 | Uma desativação nunca é bloqueada; quem dependia da troca é marcado |
| R-01, R-05, R-06 | A troca conta períodos, e não minutos; uma passada pode ser editada mantendo a data; a janela da troca é de 4 semanas |
| N-02, N-03, N-04 | O lembrete é às 06:30; ninguém é avisado da própria ação; os avisos são guardados por 12 meses |
| DB-01 | Como o dashboard conta |
| E-02 | Só push |
| T-01 | Limites dos textos: 255 caracteres na justificativa, 1.000 nos motivos |

Um código tem dois sentidos: ao lado de um evento do calendário, `R-01` fala dos anos aceitos (2000 a 2100) e de o evento terminar no máximo no ano seguinte.

### Versões posteriores

| Código | O quê |
| --- | --- |
| V-01 | Só a grade diz quem dá aula para cada turma; um cadastro separado foi removido |
| V-03 | Conquistas |
| V-04, V-06 | Afastamento de vários dias e a tela de entrada dele |
| V-07 | Marca da instituição, só na hora do build |
| V-09 | Termos de uso e privacidade |
| V-10 | "Posso substituir" |
| V-11 | Lembrete uma hora antes |

### Códigos técnicos

| Código | O quê |
| --- | --- |
| C-01 a C-42 | Mudanças do contrato, em ordem. O texto ao lado de cada um diz o que é |
| D1 a D8 | Detalhes do afastamento de vários dias. Por exemplo, D4: uma aula cujo substituto falha é registrada sem ele; D5: uma troca não pode devolver uma aula dentro do afastamento |
| M5-1 a M8-8 | Detalhes definidos no desenvolvimento das trocas (M5), do histórico (M6), das notificações (M7) e da importação (M8) |
| M0 a M9 | Os marcos do desenvolvimento |
| O-02, O-07, O-13 | Domínios de login do dev; e-mails avulsos permitidos na produção; o app não filtra a escolha da conta Google |
| O-04 | Instâncias sempre ligadas na produção: primeiro 1, depois 0 |
| O-14 | Medições da importação |
| ADR-011, ADR-015 | O app escolhe o texto pelo `code` do erro; os erros de regra usam 422 com código próprio |
| ARQ-02 | A importação é confirmada numa única requisição |
| ARQ-04 | O emulador não reproduz a disputa real entre transações |
| ARQ-07 | A única escrita do app no Firestore é marcar uma notificação como lida |
| ARQ-11 | Repetir um comando que já deu certo devolve o estado atual |
| ARQ-13 | Um push pode chegar duas vezes, então o app descarta o repetido |
| ARQ-16 | Numa troca, o docente da troca é o substituto |
| R2-ARQ-05, R2-ARQ-07, R3-ARQ-03, R3-ARQ-08 | Apontamentos de revisão sobre o mesmo assunto do texto em volta |
| S-12, S-14, S-15, S-22, S-27 | A troca nasce com o docente dela; é ele quem aceita; ela aparece nas duas semanas; um período em uso ganha versão nova; a verificação do domínio é exata |
| P-10, D-03, T-04, T-05 | Primeira entrega de ponta a ponta; partida a frio; ferramentas de qualidade do código; testes sem Docker |

### Telas

| Código | Tela |
| --- | --- |
| AUTH-01 a AUTH-06 | Verificação da sessão, login, acesso negado, acesso desativado, permissão de notificações, atualização necessária |
| SUB-01 a SUB-08 | Semana, detalhe, formulário, cancelar, aceitar ou recusar, desistir, reabrir, bloqueio por dependência |
| HIS-01, HIS-02 | Histórico, filtros |
| NOT-01, PER-01 | Notificações, perfil |
| TER-01, TER-02 | Aceite e leitura dos termos |
| ADM-00 a ADM-13 | Início da gestão, dashboard, usuários, cursos, turmas, disciplinas, horários, grade, importação, exportação, semestres, calendário |
