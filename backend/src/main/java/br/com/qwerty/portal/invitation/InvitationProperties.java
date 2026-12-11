package br.com.qwerty.portal.invitation;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("portal.invitations")
public record InvitationProperties(Duration ttl) {

    public InvitationProperties {
        if (ttl == null) {
            ttl = Duration.ofDays(7);
        }
    }
}
