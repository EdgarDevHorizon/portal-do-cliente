package br.com.qwerty.portal.project;

import java.util.UUID;

/** Projeto em que o usuario foi incluido, com a flag de aprovador designado. */
public record Membership(UUID projectId, UUID clientId, String code, String name, boolean approver) {
}
