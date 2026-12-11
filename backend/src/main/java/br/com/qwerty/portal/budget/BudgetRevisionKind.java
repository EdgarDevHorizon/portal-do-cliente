package br.com.qwerty.portal.budget;

/**
 * Como a revisao nasceu, derivado do estado anterior:
 * INICIAL (primeira), REVISAO (proposta ajustada), APROVACAO (proposta aprovada),
 * ADITIVO (mudanca depois que o orcamento ja estava aprovado).
 */
public enum BudgetRevisionKind {
    INICIAL, REVISAO, APROVACAO, ADITIVO;

    static BudgetRevisionKind next(BudgetRevision previous, BudgetStatus newStatus) {
        if (previous == null) {
            return INICIAL;
        }
        if (previous.getStatus() == BudgetStatus.APROVADO) {
            return ADITIVO;
        }
        return newStatus == BudgetStatus.APROVADO ? APROVACAO : REVISAO;
    }
}
