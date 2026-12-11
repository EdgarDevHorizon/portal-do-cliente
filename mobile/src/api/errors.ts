/** Erro no formato problem+json (RFC 9457) devolvido pelo backend. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  code?: string;
  detail?: string;
  errors?: { field: string; message: string }[];
}

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly problem: ProblemDetail | null;

  constructor(status: number, code: string, message: string, problem: ProblemDetail | null = null) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.problem = problem;
  }
}

/** Falha de rede: o servidor não respondeu. */
export class NetworkError extends Error {
  constructor(cause: unknown) {
    super('Não foi possível falar com o servidor. Verifique a conexão e o endereço da API.');
    this.name = 'NetworkError';
    this.cause = cause;
  }
}

const FRIENDLY_MESSAGES: Record<string, string> = {
  unauthenticated: 'Sua sessão expirou. Entre novamente.',
  invalid_credentials: 'E-mail ou senha incorretos.',
  forbidden: 'Você não tem permissão para esta ação.',
  not_found: 'Não encontramos este item.',
  version_not_current: 'Esta versão não é mais a atual. Atualize a tela.',
  already_approved: 'Esta versão já foi aprovada.',
  open_comments_pending: 'Existem ajustes em aberto nesta versão.',
  not_approver: 'Só o aprovador designado do projeto pode aprovar.',
  rate_limited: 'Muitas tentativas. Aguarde um pouco e tente de novo.',
  version_not_in_review: 'Esta versão não está mais aguardando revisão.',
  version_locked: 'Esta versão não recebe novos ajustes.',
  invalid_anchor: 'O ponto marcado está fora do vídeo ou da imagem.',
  thread_depth: 'Responda ao comentário original da conversa.',
  idempotency_key_reused: 'Este envio já foi usado em outra ação. Tente de novo.',
  not_a_change_request: 'Só o comentário original do ajuste tem status.',
  version_not_ready: 'O arquivo ainda está sendo processado.',
  version_not_approved: 'O arquivo final fica disponível depois da aprovação.',
  download_unavailable: 'O arquivo desta versão não está disponível para download.',
  ai_disabled: 'O assistente de IA ainda não foi ativado pela QWERTY.',
  ai_quota_exhausted: 'O assistente está sem créditos no provedor de IA no momento. Avise a QWERTY.',
  ai_provider_error: 'O assistente não respondeu agora. Tente de novo em instantes.',
  message_too_long: 'Sua pergunta ficou longa demais. Resuma um pouco.',
  invalid_client: 'Escolha um cliente válido.',
  invalid_project: 'O projeto escolhido não é deste cliente.',
  validation_error: 'Confira os dados informados.',
  budget_not_found: 'Este projeto ainda não tem orçamento.',
  budget_already_approved: 'Orçamento aprovado só muda por aditivo.',
  budget_changed: 'O orçamento foi alterado por outra pessoa. Atualize a tela.',
  budget_unchanged: 'Nada mudou em relação à revisão atual.',
  concurrent_update: 'Este item foi alterado ao mesmo tempo por outra pessoa. Atualize e tente de novo.',
  conflict: 'A operação conflita com o estado atual. Atualize a tela.',
  code_in_use: 'Já existe um projeto com este código. Escolha outro.',
  client_not_found: 'Escolha um cliente válido.',
  invalid_dates: 'O prazo não pode ser antes do início.',
  email_in_use: 'Já existe uma conta com este e-mail.',
  invitation_invalid: 'Convite inválido, expirado ou já usado. Peça um novo à QWERTY.',
  wrong_password: 'A senha atual não confere.',
  same_password: 'A senha nova precisa ser diferente da atual.',
  approver_requires_project: 'Escolha o projeto da pessoa aprovadora.',
};

/** Mensagem em português para mostrar ao usuário. */
export function userMessage(error: unknown): string {
  if (error instanceof ApiError) {
    return FRIENDLY_MESSAGES[error.code] ?? 'Algo deu errado. Tente novamente.';
  }
  if (error instanceof NetworkError) {
    return error.message;
  }
  return 'Algo deu errado. Tente novamente.';
}
