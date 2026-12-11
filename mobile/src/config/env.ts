/**
 * Configuração lida de variaveis EXPO_PUBLIC_* (embutidas no bundle pelo Expo).
 * Nunca coloque segredos aqui: tudo o que está neste arquivo fica visível no app.
 */
function parseBoolean(value: string | undefined): boolean {
  return value === 'true' || value === '1';
}

function normalizeBaseUrl(value: string | undefined): string {
  return (value ?? '').trim().replace(/\/+$/, '');
}

export const env = {
  apiUrl: normalizeBaseUrl(process.env.EXPO_PUBLIC_API_URL),
  useMock: parseBoolean(process.env.EXPO_PUBLIC_USE_MOCK),
} as const;

export const API_PREFIX = '/api/v1';
