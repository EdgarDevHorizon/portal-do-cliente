import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react-native';
import type { ReactNode } from 'react';

import { mockUsers } from '@/api/mock/data';
import { tokenHolder } from '@/auth/token-holder';
import { useSessionStore } from '@/auth/session-store';
import { RateAppCard } from '@/features/account/RateAppCard';
import { MetricsScreen } from '@/features/metrics/MetricsScreen';

jest.mock('@/config/env', () => ({ env: { apiUrl: '', useMock: true }, API_PREFIX: '/api/v1' }));

const WAIT = { timeout: 8_000 };
jest.setTimeout(30_000);

function signInAs(userId: string) {
  const me = mockUsers.find((u) => u.me.id === userId)!.me;
  tokenHolder.set(`mock.${userId}`);
  useSessionStore.setState({ status: 'signedIn', user: me });
}

function wrapper({ children }: { children: ReactNode }) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity }, mutations: { gcTime: Infinity } } });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

describe('painel do admin', () => {
  it('admin vê projetos, clientes e avaliação, sem faturas nem recebimentos', async () => {
    signInAs('u-admin');
    await render(<MetricsScreen />, { wrapper });
    expect(await screen.findByText('PROJETOS ATIVOS', {}, WAIT)).toBeOnTheScreen();
    expect(screen.getByText('Clientes ativos')).toBeOnTheScreen();
    expect(screen.queryByText('Faturas emitidas')).toBeNull();
    expect(screen.getAllByText('Avaliação do app')).toHaveLength(2); // quadradinho e seção
    expect(screen.queryByText('Quem mais pagou')).toBeNull();
    expect(screen.queryByText('RECEBIDO ESTE MÊS')).toBeNull();
  });

  it('quem não é admin não vê os números', async () => {
    signInAs('u-staff');
    await render(<MetricsScreen />, { wrapper });
    expect(screen.getByText('Área do administrador')).toBeOnTheScreen();
    expect(screen.queryByText('PROJETOS ATIVOS')).toBeNull();
  });
});

describe('avaliação do app', () => {
  it('escolhe a nota, envia e confirma', async () => {
    signInAs('u-revisor');
    await render(<RateAppCard />, { wrapper });
    const send = await screen.findByRole('button', { name: 'Enviar avaliação' }, WAIT);
    expect(send).toBeDisabled();
    await fireEvent.press(screen.getByRole('radio', { name: /4 estrelas/ }));
    expect(screen.getByText('Muito bom')).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: 'Enviar avaliação' }));
    expect(await screen.findByText('Avaliação enviada. Valeu!', {}, WAIT)).toBeOnTheScreen();
    expect(screen.getByRole('button', { name: 'Atualizar avaliação' })).toBeOnTheScreen();
  });
});
