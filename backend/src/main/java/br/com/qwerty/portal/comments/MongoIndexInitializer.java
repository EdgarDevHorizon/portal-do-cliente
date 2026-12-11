package br.com.qwerty.portal.comments;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver;
import org.springframework.data.mongodb.core.mapping.MongoMappingContext;
import org.springframework.stereotype.Component;

import br.com.qwerty.portal.activity.ActivityEventDocument;
import br.com.qwerty.portal.ai.AiChatMessageDocument;

/** Cria os indices declarados nos documentos (a criacao automatica do Spring Data fica desligada). */
@Component
public class MongoIndexInitializer {

    private final MongoTemplate mongoTemplate;
    private final MongoMappingContext mappingContext;

    public MongoIndexInitializer(MongoTemplate mongoTemplate, MongoMappingContext mappingContext) {
        this.mongoTemplate = mongoTemplate;
        this.mappingContext = mappingContext;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void createIndexes() {
        MongoPersistentEntityIndexResolver resolver = new MongoPersistentEntityIndexResolver(mappingContext);
        for (Class<?> type : new Class<?>[] {CommentDocument.class, ActivityEventDocument.class,
                AiChatMessageDocument.class}) {
            IndexOperations ops = mongoTemplate.indexOps(type);
            resolver.resolveIndexFor(type).forEach(ops::createIndex);
        }
        // Idempotency-Key de comentario: unica por autor, so quando informada (indice parcial).
        mongoTemplate.indexOps(CommentDocument.class).createIndex(new Index()
                .on("authorId", Sort.Direction.ASC).on("idempotencyKey", Sort.Direction.ASC)
                .named("idempotency").unique()
                .partial(PartialIndexFilter.of(Criteria.where("idempotencyKey").exists(true).type(2))));
    }
}
