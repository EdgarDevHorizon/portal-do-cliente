import * as SecureStore from 'expo-secure-store';

/** Persistência do JWT no armazenamento seguro do sistema (Keychain no iOS, Keystore no Android). */
const STORAGE_KEY = 'qwerty.session';

export interface StoredSession {
  token: string;
  expiresAt: string;
}

export async function loadStoredSession(now: Date = new Date()): Promise<StoredSession | null> {
  const raw = await SecureStore.getItemAsync(STORAGE_KEY);
  if (!raw) {
    return null;
  }
  try {
    const parsed = JSON.parse(raw) as Partial<StoredSession>;
    if (typeof parsed.token !== 'string' || typeof parsed.expiresAt !== 'string') {
      await clearStoredSession();
      return null;
    }
    if (new Date(parsed.expiresAt).getTime() <= now.getTime()) {
      await clearStoredSession();
      return null;
    }
    return { token: parsed.token, expiresAt: parsed.expiresAt };
  } catch {
    // Conteúdo corrompido: descartamos e o usuário entra de novo.
    await clearStoredSession();
    return null;
  }
}

export async function saveStoredSession(session: StoredSession): Promise<void> {
  await SecureStore.setItemAsync(STORAGE_KEY, JSON.stringify(session));
}

export async function clearStoredSession(): Promise<void> {
  await SecureStore.deleteItemAsync(STORAGE_KEY);
}
