import type { BudgetRevisionKind, BudgetStatus, ProjectBudget, UserRole } from '@/api/types';

import { parseAmountToCents, parseDateInput } from './parse';
import type { StatusLabel } from './labels';

/** Como no backend: o admin e o cliente do projeto veem o orçamento; a equipe (STAFF) nunca vê valores. */
export function canSeeBudget(role: UserRole | undefined): boolean {
  return role === 'ADMIN' || role === 'CLIENT';
}

export const BUDGET_STATUS_LABEL: Record<BudgetStatus, StatusLabel> = {
  PROPOSTO: { label: 'Proposto', tone: 'warning' },
  APROVADO: { label: 'Aprovado', tone: 'success' },
};

export const BUDGET_KIND_LABEL: Record<BudgetRevisionKind, string> = {
  INICIAL: 'Orçamento inicial',
  REVISAO: 'Proposta revisada',
  APROVACAO: 'Aprovação',
  ADITIVO: 'Aditivo',
};

/** Centavos para o texto do campo de valor (150050 → "1.500,50"), no formato que parseAmountToCents aceita. */
export function centsToInput(cents: number): string {
  const safe = Math.max(0, Math.round(cents));
  const reais = String(Math.floor(safe / 100)).replace(/\B(?=(\d{3})+(?!\d))/g, '.');
  return `${reais},${String(safe % 100).padStart(2, '0')}`;
}

export interface BudgetDraftInput {
  amount: string;
  description: string;
  status: BudgetStatus;
  approvedOn: string;
}

/**
 * Valida o formulário do orçamento. Devolve a mensagem do primeiro problema, ou null.
 * current: orçamento vigente (null ao criar). Aprovado não volta a proposto.
 */
export function validateBudgetDraft(input: BudgetDraftInput, current: ProjectBudget | null): string | null {
  if (parseAmountToCents(input.amount) === null) return 'Informe um valor válido, por exemplo 12.000,00.';
  if (!input.description.trim()) return 'Descreva o escopo do orçamento.';
  if (input.description.trim().length > 4000) return 'A descrição pode ter até 4000 caracteres.';
  if (current?.status === 'APROVADO' && input.status !== 'APROVADO') {
    return 'Orçamento aprovado só muda por aditivo.';
  }
  if (input.status === 'APROVADO' && input.approvedOn.trim() && !parseDateInput(input.approvedOn)) {
    return 'Informe a data de aprovação no formato DD/MM/AAAA.';
  }
  return null;
}

/** Título do botão de gravar, conforme o que a revisão vai virar. */
export function budgetSaveLabel(current: ProjectBudget | null, status: BudgetStatus): string {
  if (!current) return 'Criar orçamento';
  if (current.status === 'APROVADO') return 'Registrar aditivo';
  return status === 'APROVADO' ? 'Aprovar orçamento' : 'Salvar revisão';
}
