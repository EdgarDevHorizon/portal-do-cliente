import { env } from '@/config/env';
import { tokenHolder } from '@/auth/token-holder';

import { createHttpClient } from './http';
import { createHttpApi } from './http-api';
import { createMockApi } from './mock/mock-api';
import type { PortalApi } from './portal-api';

/** Instância única da API usada pelo app. O modo mock é escolhido por EXPO_PUBLIC_USE_MOCK. */
export const api: PortalApi = env.useMock
  ? createMockApi(tokenHolder.get)
  : createHttpApi(
      createHttpClient({
        baseUrl: env.apiUrl,
        getToken: tokenHolder.get,
        onUnauthorized: tokenHolder.notifyUnauthorized,
      }),
    );

export type { PortalApi } from './portal-api';
export * from './types';
export { ApiError, NetworkError, userMessage } from './errors';
