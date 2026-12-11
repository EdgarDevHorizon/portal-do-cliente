import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react-native';
import type { ReactNode } from 'react';

import { ApiError } from '@/api/errors';
import { mockUsers } from '@/api/mock/data';
import { createMockApi } from '@/api/mock/mock-api';
import type { Me, ProjectBudget } from '@/api/types';
import { tokenHolder } from '@/auth/token-holder';
import { useSessionStore } from '@/auth/session-store';
import {
  budgetSaveLabel,
  canSeeBudget,
  centsToInput,
  validateBudgetDraft,
} from '@/domain/budget';
import { parseAmountToCents } from '@/domain/parse';
import { BudgetCard } from '@/features/projects/BudgetCard';

// As telas usam o backend mock (sem servidor).
// O calendário nativo não roda no Jest: aqui o campo de data vira um texto (DD/MM/AAAA → AAAA-MM-DD).
jest.mock('@/components/DateField', () => {
  const { TextInput } = jest.requireActual('react-native');
  const { parseDateInput } = jest.requireActual('@/domain/parse');
  return {
    DateField: ({ label, onChange }: { label: string; onChange: (iso: string | null) => void }) => (
      <TextInput accessibilityLabel={label} onChangeText={(t: string) => onChange(parseDateInput(t))} />
    ),
  };
});

jest.mock('@/config/env', () => ({ env: { apiUrl: '', useMock: true }, API_PREFIX: '/api/v1' }));
jest.mock('expo-router', () => ({ router: { push: jest.fn(), back: jest.fn() }, Stack: { Screen: () => null } }));

const WAIT = { timeout: 8_000 };
jest.setTimeout(30_000);

function budget(overrides: Partial<ProjectBudget> = {}): ProjectBudget {
  return {
    projectId: 'p-1', revision: 1, status: 'APROVADO', kind: 'INICIAL', amountCents: 1_000_000,
    approvedAmountCents: 1_000_000, currency: 'BRL', description: 'Escopo', approvedOn: '2026-11-01',
    updatedAt: '2026-11-01T12:00:00Z', revisions: [], ...overrides,
  };
}

function apiAs(userId: string) {
  return createMockApi(() => `mock.${userId}`, 0);
}

async function expectError(promise: Promise<unknown>, status: number, code?: string) {
  await expect(promise).rejects.toBeInstanceOf(ApiError);
  await promise.catch((e: ApiError) => {
    expect(e.status).toBe(status);
    if (code) expect(e.code).toBe(code);
  });
}

describe('regras do orçamento', () => {
  it('só admin e cliente veem o orçamento', () => {
    expect(canSeeBudget('ADMIN')).toBe(true);
    expect(canSeeBudget('CLIENT')).toBe(true);
    expect(canSeeBudget('STAFF')).toBe(false);
    expect(canSeeBudget(undefined)).toBe(false);
  });

  it('valor gravado volta para o campo no formato aceito', () => {
    expect(centsToInput(123_456_789)).toBe('1.234.567,89');
    expect(centsToInput(500)).toBe('5,00');
    expect(parseAmountToCents(centsToInput(1_250_050))).toBe(1_250_050);
  });

  it('formulário: aprovado não volta a proposto e o botão diz o que vai acontecer', () => {
    const approved = budget();
    expect(validateBudgetDraft({ amount: '10.000,00', description: 'x', status: 'PROPOSTO', approvedOn: '' }, approved)).toMatch(/aditivo/);
    expect(validateBudgetDraft({ amount: '', description: 'x', status: 'PROPOSTO', approvedOn: '' }, null)).toMatch(/valor/);
    expect(validateBudgetDraft({ amount: '1,00', description: ' ', status: 'PROPOSTO', approvedOn: '' }, null)).toMatch(/escopo/);
    expect(validateBudgetDraft({ amount: '1,00', description: 'x', status: 'APROVADO', approvedOn: '31/02/2026' }, null)).toMatch(/data/);
    expect(validateBudgetDraft({ amount: '1,00', description: 'x', status: 'APROVADO', approvedOn: '' }, null)).toBeNull();
    expect(budgetSaveLabel(null, 'PROPOSTO')).toBe('Criar orçamento');
    expect(budgetSaveLabel(budget({ status: 'PROPOSTO' }), 'APROVADO')).toBe('Aprovar orçamento');
    expect(budgetSaveLabel(approved, 'APROVADO')).toBe('Registrar aditivo');
  });
});

describe('mock: orçamento (coerente com o backend)', () => {
  it('equipe recebe 404 e cliente fora do projeto também', async () => {
    await expectError(apiAs('u-staff').getBudget('p-institucional'), 404, 'not_found');
    await expectError(apiAs('u-revisor').getBudget('p-landing'), 404, 'not_found');
    await expectError(apiAs('u-aprovador').getBudget('p-black-friday'), 404, 'not_found');
  });

  it('orçamento sem totais de faturas; projeto sem orçamento devolve null', async () => {
    const admin = apiAs('u-admin');
    const landing = await admin.getBudget('p-landing');
    expect(landing).toMatchObject({ status: 'APROVADO', amountCents: 1_200_000 });
    expect(landing).not.toHaveProperty('billedCents');
    expect(landing).not.toHaveProperty('remainingCents');
    expect(await apiAs('u-aprovador').getBudget('p-institucional')).toMatchObject({ amountCents: 2_000_000 });
    expect(await admin.getBudget('p-black-friday')).toBeNull();
  });

  it('só o admin altera; aprovado vira aditivo e o histórico guarda as revisões', async () => {
    await expectError(apiAs('u-aprovador').saveBudget('p-landing', { amountCents: 1, description: 'x', status: 'APROVADO' }), 403);
    await expectError(apiAs('u-staff').saveBudget('p-institucional', { amountCents: 1, description: 'x', status: 'APROVADO' }), 404);

    const admin = apiAs('u-admin');
    await expectError(
      admin.saveBudget('p-landing', { amountCents: 1_000_000, description: 'x', status: 'PROPOSTO' }),
      422,
      'budget_already_approved',
    );
    await expectError(
      admin.saveBudget('p-landing', { amountCents: 1_500_000, description: 'x', status: 'APROVADO', expectedRevision: 0 }),
      409,
      'budget_changed',
    );
    const amended = await admin.saveBudget('p-landing', {
      amountCents: 1_500_000, description: 'Landing + blog', status: 'APROVADO', note: 'Blog', expectedRevision: 1,
    });
    expect(amended).toMatchObject({ revision: 2, kind: 'ADITIVO', amountCents: 1_500_000 });
    expect(amended.revisions.map((r) => r.amountCents)).toEqual([1_500_000, 1_200_000]);

    const created = await admin.saveBudget('p-black-friday', { amountCents: 1_000_000, description: 'Campanha', status: 'PROPOSTO' });
    expect(created).toMatchObject({ revision: 1, kind: 'INICIAL', status: 'PROPOSTO', approvedAmountCents: null });
  });
});

function signInAs(userId: string): Me {
  const me = mockUsers.find((u) => u.me.id === userId)!.me;
  tokenHolder.set(`mock.${userId}`);
  useSessionStore.setState({ status: 'signedIn', user: me });
  return me;
}

function wrapper({ children }: { children: ReactNode }) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity }, mutations: { gcTime: Infinity } } });
  return <QueryClientProvider client={client}>{children}</QueryClientProvider>;
}

describe('card "Orçamento" no detalhe do projeto', () => {
  it('cliente vê o valor aprovado e o histórico, sem botão de edição nem valores de cobrança', async () => {
    signInAs('u-aprovador');
    await render(<BudgetCard projectId="p-institucional" role="CLIENT" />, { wrapper });
    expect(await screen.findByLabelText(/^Valor aprovado: R\$\s20\.000,00$/, {}, WAIT)).toBeOnTheScreen();
    expect(screen.queryByLabelText(/^Faturado:/)).toBeNull();
    expect(screen.queryByLabelText(/^Saldo a faturar:/)).toBeNull();
    expect(screen.queryByRole('button', { name: /aditivo|Editar orçamento/ })).toBeNull();

    await fireEvent.press(screen.getByRole('button', { name: 'Ver histórico (3 revisões)' }));
    expect(screen.getByText('3. Aditivo')).toBeOnTheScreen();
    expect(screen.getByText('1. Orçamento inicial')).toBeOnTheScreen();
  });

  it('equipe não vê o card', async () => {
    signInAs('u-staff');
    await render(<BudgetCard projectId="p-institucional" role="STAFF" />, { wrapper });
    expect(screen.queryByText('Orçamento')).toBeNull();
  });

  it('admin registra um aditivo e o histórico ganha uma revisão', async () => {
    signInAs('u-admin');
    await render(<BudgetCard projectId="p-landing" role="ADMIN" />, { wrapper });
    await fireEvent.press(await screen.findByRole('button', { name: 'Registrar aditivo' }, WAIT));
    await fireEvent.changeText(screen.getByLabelText('Valor do orçamento em reais'), '15.000,00');
    await fireEvent.changeText(screen.getByLabelText('Motivo da alteração'), 'Blog');
    await fireEvent.press(screen.getAllByRole('button', { name: 'Registrar aditivo' }).at(-1)!);
    expect(await screen.findByLabelText(/^Valor aprovado: R\$\s15\.000,00$/, {}, WAIT)).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: 'Ver histórico (2 revisões)' }));
    expect(screen.getByText('2. Aditivo')).toBeOnTheScreen();
  });

  it('admin cria orçamento num projeto sem orçamento', async () => {
    signInAs('u-admin');
    await render(<BudgetCard projectId="p-black-friday" role="ADMIN" />, { wrapper });
    expect(await screen.findByText('Este projeto ainda não tem orçamento.', {}, WAIT)).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: 'Criar orçamento' }));
    await fireEvent.changeText(screen.getByLabelText('Valor do orçamento em reais'), '8.000,00');
    await fireEvent.changeText(screen.getByLabelText('Escopo do orçamento'), 'Peças e vídeos curtos');
    await fireEvent.press(screen.getAllByRole('button', { name: 'Criar orçamento' }).at(-1)!);
    expect(await screen.findByLabelText(/^Valor proposto: R\$\s8\.000,00$/, {}, WAIT)).toBeOnTheScreen();
  });
});
