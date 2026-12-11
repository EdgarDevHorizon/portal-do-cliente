package br.com.qwerty.portal.deliverable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface DeliverableRepository extends JpaRepository<Deliverable, UUID> {

    @Query("""
            select d from Deliverable d
            where d.clientId = :clientId and d.projectId = :projectId and d.deletedAt is null
            order by d.createdAt
            """)
    List<Deliverable> findActive(@Param("clientId") UUID clientId, @Param("projectId") UUID projectId);

    /** O cliente nao ve entregaveis sem versao publicada. */
    @Query("""
            select d from Deliverable d
            where d.clientId = :clientId and d.projectId = :projectId and d.deletedAt is null
              and d.currentVersionId is not null
            order by d.createdAt
            """)
    List<Deliverable> findPublished(@Param("clientId") UUID clientId, @Param("projectId") UUID projectId);

    @Query("select d from Deliverable d where d.id = :id and d.deletedAt is null")
    Optional<Deliverable> findActiveById(@Param("id") UUID id);

    /** Trava o entregavel: serializa publicacao e decisao sobre as versoes dele. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Deliverable d where d.id = :id and d.clientId = :clientId and d.deletedAt is null")
    Optional<Deliverable> lockById(@Param("id") UUID id, @Param("clientId") UUID clientId);
}
