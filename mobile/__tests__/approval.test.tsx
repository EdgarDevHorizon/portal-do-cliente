import { act, fireEvent, render, screen } from '@testing-library/react-native';
import { Alert } from 'react-native';

import type { Me, Version } from '@/api/types';
import { canShowApproveButton, isDesignatedApprover } from '@/domain/approval';
import { ApproveBar } from '@/features/review/ApproveBar';

const PROJECT = 'p-1';

function user(overrides: Partial<Me> = {}): Me {
  return {
    id: 'u-1',
    email: 'cliente@acme.com.br',
    fullName: 'Carla Souza',
    role: 'CLIENT',
    client: { id: 'c-1', name: 'Acme' },
    canSeeAllProjects: false,
    projects: [{ id: PROJECT, clientId: 'c-1', code: 'QW-1', name: 'Projeto', approver: true }],
    ...overrides,
  };
}

function version(overrides: Partial<Version> = {}): Version {
  return {
    id: 'v-2',
    projectId: PROJECT,
    deliverableId: 'd-1',
    deliverableTitle: 'Filme',
    mediaKind: 'VIDEO',
    versionNumber: 2,
    reviewStatus: 'IN_REVIEW',
    current: true,
    durationMs: 60_000,
    fps: 24,
    width: 1920,
    height: 1080,
    openCommentsCount: 0,
    ...overrides,
  };
}

const approverOfOtherProject = user({
  projects: [
    { id: PROJECT, clientId: 'c-1', code: 'QW-1', name: 'Projeto', approver: false },
    { id: 'p-2', clientId: 'c-1', code: 'QW-2', name: 'Outro', approver: true },
  ],
});

describe('regra do botão "Aprovar"', () => {
  it('aparece para o aprovador designado numa versão atual em revisão', () => {
    expect(canShowApproveButton(user(), version())).toBe(true);
  });

  it.each([
    ['usuário do cliente que não é aprovador', user({ projects: [{ id: PROJECT, clientId: 'c-1', code: 'QW-1', name: 'P', approver: false }] })],
    ['aprovador de outro projeto', approverOfOtherProject],
    ['usuário que não participa do projeto', user({ projects: [] })],
    ['admin (vê tudo, mas não aprova)', user({ role: 'ADMIN', client: null, canSeeAllProjects: true })],
    ['equipe QWERTY mesmo marcada como aprovadora', user({ role: 'STAFF', client: null })],
    ['sem sessão', null],
  ])('não aparece para %s', (_label, who) => {
    expect(canShowApproveButton(who, version())).toBe(false);
  });

  it.each([
    ['já aprovada', version({ reviewStatus: 'APPROVED' })],
    ['substituída por uma versão nova', version({ reviewStatus: 'SUPERSEDED', current: false })],
    ['não é a versão atual', version({ current: false })],
    ['com ajustes pedidos', version({ reviewStatus: 'CHANGES_REQUESTED' })],
    ['em rascunho', version({ reviewStatus: 'DRAFT' })],
  ])('não aparece quando a versão está %s', (_label, v) => {
    expect(canShowApproveButton(user(), v)).toBe(false);
  });

  it('isDesignatedApprover olha só o projeto da versão', () => {
    expect(isDesignatedApprover(approverOfOtherProject, PROJECT)).toBe(false);
    expect(isDesignatedApprover(approverOfOtherProject, 'p-2')).toBe(true);
  });
});

describe('ApproveBar', () => {
  beforeEach(() => {
    jest.useFakeTimers();
  });
  afterEach(() => {
    jest.useRealTimers();
    jest.restoreAllMocks();
  });

  it('mostra o botão para o aprovador e esconde para quem não é', async () => {
    const onCommit = jest.fn().mockResolvedValue(undefined);
    await render(<ApproveBar user={user()} version={version()} onCommit={onCommit} />);
    expect(screen.getByRole('button', { name: 'Aprovar v2' })).toBeOnTheScreen();

    await screen.rerender(<ApproveBar user={approverOfOtherProject} version={version()} onCommit={onCommit} />);
    expect(screen.queryByRole('button', { name: 'Aprovar v2' })).toBeNull();
    expect(screen.getByText(/aprovação é feita pelo aprovador designado/)).toBeOnTheScreen();
  });

  it('envia só depois da janela de 5 s', async () => {
    const onCommit = jest.fn().mockResolvedValue(undefined);
    await render(<ApproveBar user={user()} version={version()} onCommit={onCommit} />);

    await fireEvent.press(screen.getByRole('button', { name: 'Aprovar v2' }));
    expect(screen.getByText(/Aprovando a v2 em 5 s/)).toBeOnTheScreen();

    await act(async () => {
      jest.advanceTimersByTime(4_900);
    });
    expect(onCommit).not.toHaveBeenCalled();

    await act(async () => {
      jest.advanceTimersByTime(200);
    });
    expect(onCommit).toHaveBeenCalledTimes(1);
    expect(onCommit).toHaveBeenCalledWith(false, expect.any(String));
    expect(await screen.findByText('Versão 2 aprovada')).toBeOnTheScreen();
  });

  it('"Desfazer" dentro da janela cancela sem enviar nada', async () => {
    const onCommit = jest.fn().mockResolvedValue(undefined);
    await render(<ApproveBar user={user()} version={version()} onCommit={onCommit} />);

    await fireEvent.press(screen.getByRole('button', { name: 'Aprovar v2' }));
    await act(async () => {
      jest.advanceTimersByTime(3_000);
    });
    await fireEvent.press(screen.getByRole('button', { name: 'Desfazer' }));
    await act(async () => {
      jest.advanceTimersByTime(10_000);
    });

    expect(onCommit).not.toHaveBeenCalled();
    expect(screen.getByRole('button', { name: 'Aprovar v2' })).toBeOnTheScreen();
  });

  it('pede confirmação quando há ajustes em aberto e envia com a confirmação registrada', async () => {
    const onCommit = jest.fn().mockResolvedValue(undefined);
    const alert = jest.spyOn(Alert, 'alert');
    await render(<ApproveBar user={user()} version={version({ openCommentsCount: 3 })} onCommit={onCommit} />);

    await fireEvent.press(screen.getByRole('button', { name: 'Aprovar v2' }));
    expect(alert).toHaveBeenCalledWith(
      'Ajustes em aberto',
      'Existem 3 ajustes em aberto nesta versão. Aprovar mesmo assim?',
      expect.any(Array),
    );
    expect(screen.queryByText(/Aprovando/)).toBeNull();

    const buttons = alert.mock.calls[0]?.[2] ?? [];
    const confirm = buttons.find((b) => b.text === 'Aprovar mesmo assim');
    await act(async () => {
      confirm?.onPress?.();
    });
    await act(async () => {
      jest.advanceTimersByTime(5_000);
    });
    expect(onCommit).toHaveBeenCalledWith(true, expect.any(String));
  });

  it('cancelar a confirmação não agenda a aprovação', async () => {
    const onCommit = jest.fn().mockResolvedValue(undefined);
    const alert = jest.spyOn(Alert, 'alert');
    await render(<ApproveBar user={user()} version={version({ openCommentsCount: 1 })} onCommit={onCommit} />);

    await fireEvent.press(screen.getByRole('button', { name: 'Aprovar v2' }));
    const buttons = alert.mock.calls[0]?.[2] ?? [];
    expect(alert.mock.calls[0]?.[1]).toBe('Existe 1 ajuste em aberto nesta versão. Aprovar mesmo assim?');
    expect(buttons.find((b) => b.text === 'Cancelar')?.style).toBe('cancel');
    await act(async () => {
      jest.advanceTimersByTime(10_000);
    });
    expect(onCommit).not.toHaveBeenCalled();
  });
});
