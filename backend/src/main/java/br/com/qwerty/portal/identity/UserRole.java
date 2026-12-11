package br.com.qwerty.portal.identity;

/**
 * ADMIN: fundador, ve tudo. STAFF: equipe QWERTY, ve os projetos em que foi incluida.
 * CLIENT: usuario de uma empresa cliente, ve so os projetos em que foi incluido.
 */
public enum UserRole {
    ADMIN,
    STAFF,
    CLIENT
}
