package br.com.qwerty.portal.stage;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Toda consulta exige clientId e projectId de um projeto ja validado pelo ProjectAccessService. */
public interface StageRepository extends JpaRepository<ProjectStage, UUID> {

    @Query("""
            select s from ProjectStage s
            where s.clientId = :clientId and s.projectId = :projectId and s.deletedAt is null
            order by s.position, s.createdAt
            """)
    List<ProjectStage> findActive(@Param("clientId") UUID clientId, @Param("projectId") UUID projectId);

    @Query("""
            select s from ProjectStage s
            where s.clientId = :clientId and s.projectId = :projectId and s.deletedAt is null
              and s.clientVisible = true
            order by s.position, s.createdAt
            """)
    List<ProjectStage> findClientVisible(@Param("clientId") UUID clientId, @Param("projectId") UUID projectId);

    @Query("select s from ProjectStage s where s.id = :id and s.deletedAt is null")
    Optional<ProjectStage> findActiveById(@Param("id") UUID id);

    @Query("""
            select s.projectId, count(s), sum(case when s.status = br.com.qwerty.portal.stage.StageStatus.DONE
                                                   then 1 else 0 end)
            from ProjectStage s
            where s.projectId in :projectIds and s.deletedAt is null
            group by s.projectId
            """)
    List<Object[]> countProgress(@Param("projectIds") Collection<UUID> projectIds);
}
