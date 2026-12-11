import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react-native';
import type { ReactNode } from 'react';

import { api } from '@/api';
import { NetworkError } from '@/api/errors';
import { mockUsers } from '@/api/mock/data';
import { tokenHolder } from '@/auth/token-holder';
import { useSessionStore } from '@/auth/session-store';
import { AssistantScreen, ProjectChat } from '@/features/assistant/AssistantScreen';

// A tela usa o backend mock (sem servidor).
jest.mock('@/config/env', () => ({ env: { apiUrl: '', useMock: true }, API_PREFIX: '/api/v1' }));

const WAIT = { timeout: 8_000 };
jest.setTimeout(30_000);

function signInAs(userId: string) {
  const me = mockUsers.find((u) => u.me.id === userId)!.me;
  tokenHolder.set(`mock.${userId}`);
  useSessionStore.setState({ status: 'signedIn', user: me });
}

function wrapper({ children }: { children: ReactNode }) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity } } });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

describe('assistente de IA: estados de erro', () => {
  afterEach(() => {
    jest.restoreAllMocks();
  });

  it('falha ao carregar o histórico mostra o erro e "Tentar de novo", não uma conversa vazia', async () => {
    signInAs('u-aprovador');
    const history = jest
      .spyOn(api, 'aiChatHistory')
      .mockRejectedValueOnce(new NetworkError(new Error('offline')))
      .mockResolvedValueOnce([]);
    await render(<ProjectChat projectId="p-institucional" />, { wrapper });

    expect(await screen.findByText(/Não foi possível carregar a conversa/, {}, WAIT)).toBeOnTheScreen();
    expect(screen.queryByText('Experimente perguntar')).toBeNull();

    await fireEvent.press(screen.getByRole('button', { name: 'Tentar de novo' }));
    expect(await screen.findByText('Experimente perguntar', {}, WAIT)).toBeOnTheScreen();
    expect(history).toHaveBeenCalledTimes(2);
  });

  it('falha ao listar os projetos não vira "Nenhum projeto ainda"', async () => {
    signInAs('u-aprovador');
    jest.spyOn(api, 'listProjects').mockRejectedValue(new NetworkError(new Error('offline')));
    await render(<AssistantScreen />, { wrapper });

    expect(await screen.findByText(/Não foi possível falar com o servidor/, {}, WAIT)).toBeOnTheScreen();
    expect(screen.queryByText('Nenhum projeto ainda')).toBeNull();
  });
});
