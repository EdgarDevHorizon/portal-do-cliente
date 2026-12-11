/**
 * Token da sessão em memória, lido pelo cliente HTTP a cada requisição.
 * Fica separado do store da sessão para evitar dependência circular com a camada de API.
 */
let currentToken: string | null = null;
const unauthorizedListeners = new Set<() => void>();

export const tokenHolder = {
  get: (): string | null => currentToken,
  set: (token: string | null): void => {
    currentToken = token;
  },
  /** Avisado quando o backend responde 401 (token expirado ou revogado). */
  onUnauthorized(listener: () => void): () => void {
    unauthorizedListeners.add(listener);
    return () => unauthorizedListeners.delete(listener);
  },
  notifyUnauthorized(): void {
    unauthorizedListeners.forEach((listener) => listener());
  },
};
