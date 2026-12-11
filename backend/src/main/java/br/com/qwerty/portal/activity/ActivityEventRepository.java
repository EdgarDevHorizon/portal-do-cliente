package br.com.qwerty.portal.activity;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ActivityEventRepository extends MongoRepository<ActivityEventDocument, String> {

    List<ActivityEventDocument> findByClientIdAndProjectIdOrderByOccurredAtDesc(String clientId, String projectId,
                                                                                Pageable page);

    List<ActivityEventDocument> findByClientIdAndProjectIdAndClientVisibleTrueOrderByOccurredAtDesc(
            String clientId, String projectId, Pageable page);
}
