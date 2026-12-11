import type { Me, Version } from '@/api/types';

export type ApprovableVersion = Pick<Version, 'projectId' | 'reviewStatus' | 'current'>;

/** O usuário é o aprovador designado deste projeto? */
export function isDesignatedApprover(user: Me | null, projectId: string): boolean {
  if (!user || user.role !== 'CLIENT') {
    return false;
  }
  return user.projects.some((p) => p.id === projectId && p.approver);
}

/**
 * Regra do botão "Aprovar" (docs/decisoes.md, item 2): só aparece para o aprovador designado
 * do projeto, e só quando a versão é a atual e está aguardando revisão.
 * Admin e equipe não aprovam pelo app (registrar aprovação "em nome de" fica para depois).
 */
export function canShowApproveButton(user: Me | null, version: ApprovableVersion | null | undefined): boolean {
  if (!version) {
    return false;
  }
  return isDesignatedApprover(user, version.projectId) && version.current && version.reviewStatus === 'IN_REVIEW';
}

/** Aprovar com ajustes em aberto exige confirmação explícita. */
export function needsOpenCommentsConfirmation(openCommentsCount: number): boolean {
  return openCommentsCount > 0;
}

export function openCommentsMessage(count: number): string {
  return count === 1
    ? 'Existe 1 ajuste em aberto nesta versão. Aprovar mesmo assim?'
    : `Existem ${count} ajustes em aberto nesta versão. Aprovar mesmo assim?`;
}

/** Janela para desfazer a aprovação antes de enviá-la ao servidor. */
export const APPROVAL_UNDO_WINDOW_MS = 5_000;
