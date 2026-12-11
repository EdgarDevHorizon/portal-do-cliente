package br.com.qwerty.portal.comments;

import java.util.List;
import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Todos os metodos exigem clientId: nao existe consulta de comentario sem tenant.
 * Evite findById/findAll herdados fora de testes; use os metodos abaixo.
 */
public interface CommentRepository extends MongoRepository<CommentDocument, String> {

    Optional<CommentDocument> findByIdAndClientIdAndDeletedAtIsNull(String id, String clientId);

    /** Timeline do player (equipe: inclui notas internas). */
    List<CommentDocument> findByClientIdAndVersionIdAndDeletedAtIsNullOrderByAnchorTimeMsAscCreatedAtAsc(
            String clientId, String versionId);

    /** Timeline do cliente: so comentarios visiveis ao cliente. */
    List<CommentDocument> findByClientIdAndVersionIdAndVisibilityAndDeletedAtIsNullOrderByAnchorTimeMsAscCreatedAtAsc(
            String clientId, String versionId, CommentVisibility visibility);

    List<CommentDocument> findByClientIdAndParentIdAndDeletedAtIsNullOrderByCreatedAtAsc(String clientId,
                                                                                          String parentId);

    Optional<CommentDocument> findByAuthorIdAndIdempotencyKey(String authorId, String idempotencyKey);

    /** Painel de ajustes do projeto (somente comentarios raiz). */
    List<CommentDocument> findByClientIdAndProjectIdAndParentIdIsNullAndStatusAndDeletedAtIsNull(
            String clientId, String projectId, CommentStatus status);

    /** Comentarios raiz de um projeto (contexto do assistente de IA); o chamador filtra visibilidade e versao. */
    List<CommentDocument> findByClientIdAndProjectIdAndParentIdIsNullAndDeletedAtIsNullOrderByCreatedAtDesc(
            String clientId, String projectId);
}
