import { API_PREFIX } from '@/config/env';

import { ApiError, NetworkError, type ProblemDetail } from './errors';

export type TokenProvider = () => string | null;
export type UnauthorizedHandler = () => void;

export interface HttpClientOptions {
  baseUrl: string;
  getToken: TokenProvider;
  onUnauthorized?: UnauthorizedHandler;
  timeoutMs?: number;
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  headers?: Record<string, string>;
  /** Não envia o token (ex.: login). */
  anonymous?: boolean;
}

/** Cliente HTTP fino sobre fetch: base URL, Bearer token, timeout e erros problem+json. */
export function createHttpClient(options: HttpClientOptions) {
  const timeoutMs = options.timeoutMs ?? 20_000;

  async function request<T>(path: string, req: RequestOptions = {}): Promise<T> {
    if (!options.baseUrl) {
      throw new ApiError(0, 'missing_api_url', 'EXPO_PUBLIC_API_URL não configurada');
    }
    const headers: Record<string, string> = { Accept: 'application/json', ...req.headers };
    if (req.body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }
    const token = req.anonymous ? null : options.getToken();
    if (token) {
      headers.Authorization = `Bearer ${token}`;
    }

    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    let response: Response;
    try {
      response = await fetch(`${options.baseUrl}${API_PREFIX}${path}`, {
        method: req.method ?? 'GET',
        headers,
        body: req.body === undefined ? undefined : JSON.stringify(req.body),
        signal: controller.signal,
      });
    } catch (cause) {
      throw new NetworkError(cause);
    } finally {
      clearTimeout(timer);
    }

    if (response.status === 401 && !req.anonymous) {
      options.onUnauthorized?.();
    }
    if (!response.ok) {
      throw await toApiError(response);
    }
    if (response.status === 204) {
      return undefined as T;
    }
    return (await response.json()) as T;
  }

  return { request };
}

export type HttpClient = ReturnType<typeof createHttpClient>;

async function toApiError(response: Response): Promise<ApiError> {
  let problem: ProblemDetail | null = null;
  try {
    problem = (await response.json()) as ProblemDetail;
  } catch {
    // Corpo vazio ou não-JSON: seguimos só com o status HTTP.
  }
  const code = problem?.code ?? defaultCode(response.status);
  return new ApiError(response.status, code, problem?.detail ?? `HTTP ${response.status}`, problem);
}

function defaultCode(status: number): string {
  switch (status) {
    case 401:
      return 'unauthenticated';
    case 403:
      return 'forbidden';
    case 404:
      return 'not_found';
    case 409:
      return 'conflict';
    case 429:
      return 'rate_limited';
    default:
      return 'http_error';
  }
}
