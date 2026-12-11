import { ApiError } from '@/api/errors';
import type { Me } from '@/api/types';

/** Tamanho máximo da pergunta (o backend recusa acima disso com message_too_long). */
export const AI_MAX_MESSAGE_CHARS = 1000;

/** "Resumir ajustes com IA": só para a equipe (admin e staff). */
export function canSummarizeWithAi(user: Me | null): boolean {
  return user?.role === 'ADMIN' || user?.role === 'STAFF';
}

/** IA sem provedor no servidor: o app mostra um aviso amigável em vez de erro. */
export function isAiDisabled(error: unknown): boolean {
  return error instanceof ApiError && (error.code === 'ai_disabled' || error.status === 503);
}
