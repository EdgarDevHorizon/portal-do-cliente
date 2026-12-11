package br.com.qwerty.portal.ai;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

/** Historico do assistente: sempre por cliente, projeto e usuario. */
public interface AiChatRepository extends MongoRepository<AiChatMessageDocument, String> {

    List<AiChatMessageDocument> findByClientIdAndProjectIdAndUserIdOrderByCreatedAtDesc(String clientId,
                                                                                          String projectId,
                                                                                          String userId,
                                                                                          Pageable page);
}
