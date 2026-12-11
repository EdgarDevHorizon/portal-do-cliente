package br.com.qwerty.portal.project;

import java.util.UUID;

import br.com.qwerty.portal.identity.UserRole;

public record MemberView(UUID userId, String fullName, String email, UserRole role, boolean approver) {
}
