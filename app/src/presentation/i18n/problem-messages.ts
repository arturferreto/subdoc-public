import type { ProblemCode } from '@/data/api/errors';

export const problemMessage: Record<ProblemCode, string> = {
  VALIDATION_ERROR: 'Confira os dados informados e tente de novo.',
  UNAUTHENTICATED: 'Sua sessão expirou. Entre novamente.',
  EMAIL_DOMAIN_NOT_ALLOWED: 'Use sua conta institucional.',
  USER_NOT_AUTHORIZED: 'Seu acesso ainda não foi liberado. Procure a Direção de Ensino.',
  USER_INACTIVE: 'Seu acesso está desativado. Procure a Direção de Ensino.',
  FORBIDDEN: 'Você não tem permissão para esta ação.',
  FORBIDDEN_REQUESTER: 'Você só pode registrar substituições das suas próprias aulas.',
  JUSTIFICATION_OWNER_ONLY: 'Só quem pediu a substituição pode alterar a justificativa.',
  SUBSTITUTION_COMPLETED:
    'Esta substituição já foi concluída e só um administrador pode alterá-la.',
  NOT_DESIGNATED_SUBSTITUTE: 'Você não tem mais a indicação para esta substituição.',
  NOT_FOUND: 'Registro não encontrado.',
  SCHEDULE_CONFLICT: 'Há um conflito de horário. Revise os horários escolhidos.',
  INVALID_STATUS_TRANSITION: 'Esta ação não está disponível no status atual.',
  LAST_ADMIN: 'É preciso ter pelo menos um administrador ativo.',
  EMAIL_ALREADY_AUTHORIZED: 'Este e-mail já está cadastrado.',
  ACCOUNT_LINK_CONFLICT: 'Seu acesso precisa ser redefinido. Procure a Direção de Ensino.',
  DUPLICATE_RESOURCE: 'Já existe um cadastro com estes dados.',
  INACTIVE_REFERENCE: 'Um dos itens escolhidos está inativo. Escolha outro.',
  VERSION_MISMATCH: 'Este registro foi alterado por outra pessoa. Recarregamos os dados.',
  IDEMPOTENCY_KEY_REUSED: 'Esta operação já foi enviada com outros dados. Recomece.',
  APP_VERSION_UNSUPPORTED: 'Atualize o aplicativo para continuar.',
  PRECONDITION_REQUIRED: 'Recarregue os dados e tente de novo.',
  RATE_LIMITED: 'Muitas tentativas seguidas. Aguarde um pouco e tente de novo.',
  PAYLOAD_TOO_LARGE: 'O conteúdo enviado é grande demais.',
  INTERNAL_ERROR: 'Algo deu errado do nosso lado. Tente de novo em instantes.',
  SERVICE_UNAVAILABLE: 'O serviço está indisponível no momento. Tente de novo em instantes.',
  DATE_IN_PAST: 'Escolha uma data a partir de hoje.',
  NON_SCHOOL_DAY: 'Esta data não é dia letivo.',
  LESSON_NOT_IN_REQUESTER_SCHEDULE: 'Esta aula não está mais na grade nesta data.',
  REQUESTER_NOT_ELIGIBLE: 'Essa pessoa não pode pedir substituições.',
  SUBSTITUTE_NOT_ELIGIBLE:
    'Essa pessoa não pode receber a indicação: não tem aulas na grade ou o cadastro está inativo.',
  SWAP_RULE_VIOLATION: 'A troca não segue as regras. Revise a aula da troca.',
  ACADEMIC_TERM_NOT_CONFIGURED: 'Semestre não configurado. Cadastre as datas em Semestres.',
  TEACHING_SCHEDULE_CONFLICT:
    'Há um conflito na grade: essa pessoa ou essa turma já tem aula neste horário.',
  ACADEMIC_TERM_CONFLICT: 'As datas se sobrepõem a outro semestre.',
  IMPORT_HAS_ERRORS: 'O arquivo tem erros. Corrija as linhas indicadas e envie de novo.',
  DEPENDENT_SUBSTITUTION_EXISTS:
    'Esta substituição não pode ser desfeita enquanto outra depender dela.',
  WITHDRAWAL_DEADLINE_PASSED: 'A aula já começou: não é mais possível desistir.',
};

const fallback = 'Não foi possível concluir. Tente de novo.';

export function messageForCode(code: string | null | undefined): string {
  return code && code in problemMessage ? problemMessage[code as ProblemCode] : fallback;
}
