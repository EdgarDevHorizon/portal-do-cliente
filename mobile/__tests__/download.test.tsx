import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react-native';
import type { ReactNode } from 'react';

import type { Me, Version } from '@/api/types';
import { canSummarizeWithAi } from '@/domain/ai';
import { canDownloadFinal } from '@/domain/download';
import { ReviewTools } from '@/features/review/ReviewTools';

jest.mock('@/config/env', () => ({ env: { apiUrl: '', useMock: true }, API_PREFIX: '/api/v1' }));
jest.mock('@/features/files/share', () => ({ downloadAndShare: jest.fn(async () => undefined) }));

function me(role: Me['role']): Me {
  return {
    id: 'u', email: 'x@y.com', fullName: 'Fulano', role,
    client: role === 'CLIENT' ? { id: 'c', name: 'Acme' } : null,
    canSeeAllProjects: role === 'ADMIN', projects: [],
  };
}

function version(reviewStatus: Version['reviewStatus']): Version {
  return {
    id: 'v-1', projectId: 'p-1', deliverableId: 'd-1', deliverableTitle: 'Filme', mediaKind: 'VIDEO', versionNumber: 2,
    reviewStatus, current: true, durationMs: 60_000, fps: 24, width: 1920, height: 1080, openCommentsCount: 0,
  };
}

function wrapper({ children }: { children: ReactNode }) {
  return <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { gcTime: Infinity }, mutations: { gcTime: Infinity } } })}>{children}</QueryClientProvider>;
}

describe('regra do botão "Baixar arquivo final"', () => {
  it('só aparece depois da aprovação', () => {
    expect(canDownloadFinal(me('CLIENT'), version('APPROVED'))).toBe(true);
    expect(canDownloadFinal(me('STAFF'), version('APPROVED'))).toBe(true);
    for (const status of ['DRAFT', 'IN_REVIEW', 'CHANGES_REQUESTED', 'SUPERSEDED'] as const) {
      expect(canDownloadFinal(me('CLIENT'), version(status))).toBe(false);
    }
    expect(canDownloadFinal(null, version('APPROVED'))).toBe(false);
    expect(canDownloadFinal(me('CLIENT'), null)).toBe(false);
  });

  it('"Resumir ajustes com IA" é só da equipe', () => {
    expect(canSummarizeWithAi(me('ADMIN'))).toBe(true);
    expect(canSummarizeWithAi(me('STAFF'))).toBe(true);
    expect(canSummarizeWithAi(me('CLIENT'))).toBe(false);
    expect(canSummarizeWithAi(null)).toBe(false);
  });

  it('na revisão, o cliente vê o download só na versão aprovada e nunca o resumo com IA', async () => {
    const { rerender } = await render(<ReviewTools user={me('CLIENT')} version={version('IN_REVIEW')} />, { wrapper });
    expect(screen.queryByRole('button', { name: 'Baixar arquivo final' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Resumir ajustes com IA' })).toBeNull();
    await rerender(<ReviewTools user={me('CLIENT')} version={version('APPROVED')} />);
    expect(screen.getByRole('button', { name: 'Baixar arquivo final' })).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: 'Resumir ajustes com IA' })).toBeNull();
  });

  it('a equipe vê o resumo com IA na revisão', async () => {
    await render(<ReviewTools user={me('STAFF')} version={version('IN_REVIEW')} />, { wrapper });
    expect(screen.getByRole('button', { name: 'Resumir ajustes com IA' })).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: 'Baixar arquivo final' })).toBeNull();
  });
});
