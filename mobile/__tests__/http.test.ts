import { ApiError } from '@/api/errors';
import { createHttpClient } from '@/api/http';
import { createHttpApi } from '@/api/http-api';

type FetchMock = jest.Mock<Promise<Response>, [string, RequestInit]>;

function jsonResponse(status: number, body: unknown): Response {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: async () => body,
  } as Response;
}

function setup(status = 200, body: unknown = {}) {
  const fetchMock: FetchMock = jest.fn(async (_url: string, _init: RequestInit) => jsonResponse(status, body));
  globalThis.fetch = fetchMock as unknown as typeof fetch;
  const onUnauthorized = jest.fn();
  const http = createHttpClient({ baseUrl: 'https://api.test', getToken: () => 'tok', onUnauthorized });
  return { fetchMock, onUnauthorized, api: createHttpApi(http) };
}

describe('cliente HTTP', () => {
  it('envia a decisão com Idempotency-Key e Bearer token', async () => {
    const { fetchMock, api } = setup(201, { id: 'ap-1' });
    await api.decide('v-1', { decision: 'APPROVED', acknowledgedOpenComments: false }, 'chave-123');

    const [url, init] = fetchMock.mock.calls[0]!;
    expect(url).toBe('https://api.test/api/v1/versions/v-1/decision');
    expect(init.method).toBe('POST');
    const headers = init.headers as Record<string, string>;
    expect(headers['Idempotency-Key']).toBe('chave-123');
    expect(headers.Authorization).toBe('Bearer tok');
  });

  it('401 numa chamada autenticada avisa a sessão', async () => {
    const { onUnauthorized, api } = setup(401, { code: 'unauthenticated' });
    await expect(api.me()).rejects.toBeInstanceOf(ApiError);
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
  });

  it('401 no login (senha errada) não derruba a sessão nem envia token', async () => {
    const { fetchMock, onUnauthorized, api } = setup(401, { code: 'invalid_credentials' });
    await expect(api.login('a@b.com', 'x')).rejects.toMatchObject({ code: 'invalid_credentials' });
    expect(onUnauthorized).not.toHaveBeenCalled();
    expect((fetchMock.mock.calls[0]![1].headers as Record<string, string>).Authorization).toBeUndefined();
  });

  it('pergunta ao assistente com POST /projects/{id}/ai/chat', async () => {
    const { api, fetchMock } = setup(200, {});
    await api.aiChat('p-1', 'Qual o prazo?');
    const [url, init] = fetchMock.mock.calls[0]!;
    expect(url).toBe('https://api.test/api/v1/projects/p-1/ai/chat');
    expect(JSON.parse(String(init.body))).toEqual({ message: 'Qual o prazo?' });
  });
});
