package br.com.qwerty.portal.budget;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Toda consulta exige o par (clientId, projectId) de um projeto ja liberado pelo ProjectAccessService. */
public interface BudgetRevisionRepository extends JpaRepository<BudgetRevision, UUID> {

    @Query("""
            select r from BudgetRevision r
            where r.clientId = :clientId and r.projectId = :projectId
            order by r.revision desc
            """)
    List<BudgetRevision> findHistory(@Param("clientId") UUID clientId, @Param("projectId") UUID projectId);

    default Optional<BudgetRevision> findCurrent(UUID clientId, UUID projectId) {
        return findHistory(clientId, projectId).stream().findFirst();
    }
}
