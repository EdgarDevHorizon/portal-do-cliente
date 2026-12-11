import * as SecureStore from 'expo-secure-store';
import { act, renderRouter, screen, testRouter } from 'expo-router/testing-library';

import type { Me } from '@/api/types';
import { canEnterArea, homeRouteFor } from '@/auth/roles';
import { useSessionStore } from '@/auth/session-store';

// As telas usam o backend mock (sem servidor).
jest.mock('@/config/env', () => ({ env: { apiUrl: '', useMock: true }, API_PREFIX: '/api/v1' }));

// Primeira execução (cache frio do Jest) pode ser lenta: damos folga às buscas assíncronas.
const WAIT = { timeout: 8_000 };
jest.setTimeout(30_000);
// Caminho relativo à raiz do projeto mobile (onde o Jest roda).
const APP_DIR = './src/app';

function me(role: Me['role']): Me {
  return {
    id: 'u',
    email: 'x@y.com',
    fullName: 'Fulano',
    role,
    client: role === 'CLIENT' ? { id: 'c', name: 'Acme' } : null,
    canSeeAllProjects: role === 'ADMIN',
    projects: [],
  };
}

describe('roteamento por papel (regras)', () => {
  it('manda cada papel para a sua área', () => {
    expect(homeRouteFor('loading', null)).toBeNull();
    expect(homeRouteFor('signedOut', null)).toBe('/login');
    expect(homeRouteFor('signedIn', me('ADMIN'))).toBe('/equipe');
    expect(homeRouteFor('signedIn', me('STAFF'))).toBe('/equipe');
    expect(homeRouteFor('signedIn', me('CLIENT'))).toBe('/cliente');
  });

  it('só deixa entrar na área do próprio papel', () => {
    expect(canEnterArea('equipe', 'signedIn', me('ADMIN'))).toBe(true);
    expect(canEnterArea('cliente', 'signedIn', me('ADMIN'))).toBe(false);
    expect(canEnterArea('cliente', 'signedIn', me('CLIENT'))).toBe(true);
    expect(canEnterArea('equipe', 'signedIn', me('CLIENT'))).toBe(false);
    expect(canEnterArea('equipe', 'signedOut', null)).toBe(false);
    expect(canEnterArea('cliente', 'loading', null)).toBe(false);
  });

});

describe('roteamento por papel (app completo com Expo Router)', () => {
  async function storeSession(userId: string | null) {
    await SecureStore.deleteItemAsync('qwerty.session');
    if (userId) {
      const expiresAt = new Date(Date.now() + 3_600_000).toISOString();
      await SecureStore.setItemAsync('qwerty.session', JSON.stringify({ token: `mock.${userId}`, expiresAt }));
    }
  }

  beforeEach(() => {
    useSessionStore.setState({ status: 'loading', user: null });
  });

  it('sem sessão, abre o login', async () => {
    await storeSession(null);
    await renderRouter(APP_DIR, { initialUrl: '/' });
    expect(await screen.findByRole('button', { name: 'Entrar' }, WAIT)).toBeOnTheScreen();
    expect(screen).toHavePathname('/login');
  });

  it('admin vai para a área da equipe e vê todos os projetos', async () => {
    await storeSession('u-admin');
    await renderRouter(APP_DIR, { initialUrl: '/' });
    expect(await screen.findByText('Você vê todos os projetos (3).', {}, WAIT)).toBeOnTheScreen();
    expect(screen).toHavePathname('/equipe');
    expect(screen.getAllByText('Campanha Black Friday').length).toBeGreaterThan(0);
  });

  it('cliente vai para a sua área e vê só os projetos em que foi incluído', async () => {
    await storeSession('u-aprovador');
    await renderRouter(APP_DIR, { initialUrl: '/' });
    // O projeto aparece no botão redondo e no cartão.
    expect((await screen.findAllByText('Vídeo institucional 60s', {}, WAIT)).length).toBeGreaterThan(0);
    expect(screen).toHavePathname('/cliente');
    expect(screen.getAllByText('Landing page de lançamento').length).toBeGreaterThan(0);
    expect(screen.queryByText('Campanha Black Friday')).toBeNull();
  });

  it('cliente não entra na área da equipe nem por link direto', async () => {
    await storeSession('u-aprovador');
    await renderRouter(APP_DIR, { initialUrl: '/' });
    await screen.findAllByText('Vídeo institucional 60s', {}, WAIT);

    await act(async () => {
      try {
        await testRouter.push('/equipe');
      } catch {
        // testRouter.push confere o pathname final; aqui esperamos que o guard o recuse.
      }
    });
    expect(screen).not.toHavePathname('/equipe');
  });

  it('ao sair, volta para o login', async () => {
    await storeSession('u-admin');
    await renderRouter(APP_DIR, { initialUrl: '/' });
    await screen.findByText('Você vê todos os projetos (3).', {}, WAIT);

    await act(async () => {
      await useSessionStore.getState().signOut();
    });
    expect(await screen.findByRole('button', { name: 'Entrar' }, WAIT)).toBeOnTheScreen();
  });

  it('ao trocar de usuário no mesmo aparelho, não mostra dados em cache do anterior', async () => {
    await storeSession('u-admin');
    await renderRouter(APP_DIR, { initialUrl: '/' });
    await screen.findAllByText('Campanha Black Friday', {}, WAIT);

    await act(async () => {
      await useSessionStore.getState().signOut();
    });
    await screen.findByRole('button', { name: 'Entrar' }, WAIT);

    // Sem act(): o findByText abaixo já espera os timers de latência do mock.
    const signingIn = useSessionStore.getState().signIn('aprovador@acme.com.br', 'qwerty123');
    // O projeto aparece no botão redondo e no cartão.
    expect((await screen.findAllByText('Vídeo institucional 60s', {}, WAIT)).length).toBeGreaterThan(0);
    expect(screen.queryByText('Campanha Black Friday')).toBeNull();
    await signingIn;
  });
});
