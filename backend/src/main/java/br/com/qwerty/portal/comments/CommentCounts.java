package br.com.qwerty.portal.comments;

import java.util.List;
import java.util.UUID;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Component;

/** Contagem de ajustes em aberto: pedidos de ajuste (raiz visivel ao cliente) OPEN ou IN_PROGRESS. */
@Component
public class CommentCounts {

    static final List<CommentStatus> OPEN_STATUSES = List.of(CommentStatus.OPEN, CommentStatus.IN_PROGRESS);

    private final MongoTemplate mongo;

    public CommentCounts(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public int openChangeRequests(UUID clientId, UUID versionId) {
        Query q = Query.query(Criteria.where("clientId").is(clientId.toString())
                .and("versionId").is(versionId.toString())
                .and("parentId").isNull()
                .and("visibility").is(CommentVisibility.CLIENT)
                .and("status").in(OPEN_STATUSES)
                .and("deletedAt").isNull());
        return (int) mongo.count(q, CommentDocument.class);
    }
}
