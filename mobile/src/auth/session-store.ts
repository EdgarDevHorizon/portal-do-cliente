import { create } from 'zustand';

import { api } from '@/api';
import { ApiError } from '@/api/errors';
import type { Me } from '@/api/types';

import type { SessionStatus } from './roles';
import { tokenHolder } from './token-holder';
import { clearStoredSession, loadStoredSession, saveStoredSession } from './token-storage';

interface SessionState {
  status: SessionStatus;
  user: Me | null;
  /** Carrega o token salvo e o perfil. Chamado uma vez na abertura do app. */
  bootstrap: () => Promise<void>;
  signIn: (email: string, password: string) => Promise<void>;
  signOut: () => Promise<void>;
  /** Recarrega GET /me (ex.: depois de mudar a designação de aprovador). */
  refreshUser: () => Promise<void>;
}

export const useSessionStore = create<SessionState>((set, get) => ({
  status: 'loading',
  user: null,

  async bootstrap() {
    const stored = await loadStoredSession().catch(() => null);
    if (!stored) {
      tokenHolder.set(null);
      set({ status: 'signedOut', user: null });
      return;
    }
    tokenHolder.set(stored.token);
    try {
      const user = await api.me();
      set({ status: 'signedIn', user });
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        // Token expirado ou revogado: descarta.
        await get().signOut();
        return;
      }
      // Servidor fora do ar ou sem rede: mostra o login, mas guarda o token para a próxima abertura.
      tokenHolder.set(null);
      set({ status: 'signedOut', user: null });
    }
  },

  async signIn(email, password) {
    const token = await api.login(email.trim(), password);
    tokenHolder.set(token.accessToken);
    try {
      const user = await api.me();
      await saveStoredSession({ token: token.accessToken, expiresAt: token.expiresAt });
      set({ status: 'signedIn', user });
    } catch (error) {
      tokenHolder.set(null);
      throw error;
    }
  },

  async signOut() {
    tokenHolder.set(null);
    set({ status: 'signedOut', user: null });
    await clearStoredSession().catch(() => undefined);
  },

  async refreshUser() {
    const user = await api.me();
    set({ user });
  },
}));

// 401 em qualquer chamada encerra a sessão local.
tokenHolder.onUnauthorized(() => {
  if (useSessionStore.getState().status === 'signedIn') {
    void useSessionStore.getState().signOut();
  }
});
