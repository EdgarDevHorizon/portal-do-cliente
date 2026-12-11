package br.com.qwerty.portal.project;

import java.io.Serializable;
import java.util.UUID;

public record ProjectMemberId(UUID projectId, UUID userId) implements Serializable {

    /** Exigido pelo JPA para chaves compostas via @IdClass. */
    public ProjectMemberId() {
        this(null, null);
    }
}
