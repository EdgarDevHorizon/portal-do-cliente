package br.com.qwerty.portal.deliverable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VersionRepository extends JpaRepository<DeliverableVersion, UUID> {

    @Query("""
            select v from DeliverableVersion v
            where v.clientId = :clientId and v.deliverableId = :deliverableId
            order by v.versionNumber desc
            """)
    List<DeliverableVersion> findByDeliverable(@Param("clientId") UUID clientId,
                                               @Param("deliverableId") UUID deliverableId);

    @Query("""
            select v from DeliverableVersion v
            where v.clientId = :clientId and v.deliverableId = :deliverableId
              and v.reviewStatus <> br.com.qwerty.portal.deliverable.VersionReviewStatus.DRAFT
            order by v.versionNumber desc
            """)
    List<DeliverableVersion> findPublishedByDeliverable(@Param("clientId") UUID clientId,
                                                        @Param("deliverableId") UUID deliverableId);

    @Query("select coalesce(max(v.versionNumber), 0) from DeliverableVersion v where v.deliverableId = :deliverableId")
    int maxVersionNumber(@Param("deliverableId") UUID deliverableId);

    /** Ultima versao (inclusive rascunho) de cada entregavel, para a equipe. */
    @Query("""
            select v from DeliverableVersion v
            where v.deliverableId in :ids and v.versionNumber =
                  (select max(v2.versionNumber) from DeliverableVersion v2 where v2.deliverableId = v.deliverableId)
            """)
    List<DeliverableVersion> findLatestOf(@Param("ids") Collection<UUID> deliverableIds);

    Optional<DeliverableVersion> findByIdAndClientId(UUID id, UUID clientId);

    @Query("select v from DeliverableVersion v where v.clientId = :clientId and v.projectId = :projectId")
    List<DeliverableVersion> findByProject(@Param("clientId") UUID clientId, @Param("projectId") UUID projectId);
}
