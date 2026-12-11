package br.com.qwerty.portal.project;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Consultas de projeto. As variantes "OfMember" exigem vinculo em project_members;
 * as "OfClientMember" tambem exigem que o projeto seja do cliente do usuario (defesa em profundidade).
 */
public interface ProjectRepository extends JpaRepository<Project, UUID> {

    Optional<Project> findByIdAndDeletedAtIsNull(UUID id);

    boolean existsByCode(String code);

    @Query("select p from Project p where p.deletedAt is null order by p.createdAt desc")
    List<Project> findAllActive();

    @Query("""
            select p from Project p
            where p.deletedAt is null
              and p.id in (select m.projectId from ProjectMember m where m.userId = :userId)
            order by p.createdAt desc
            """)
    List<Project> findAllOfMember(@Param("userId") UUID userId);

    @Query("""
            select p from Project p
            where p.deletedAt is null and p.clientId = :clientId
              and p.id in (select m.projectId from ProjectMember m
                           where m.userId = :userId and m.clientId = :clientId)
            order by p.createdAt desc
            """)
    List<Project> findAllOfClientMember(@Param("userId") UUID userId, @Param("clientId") UUID clientId);

    @Query("""
            select p from Project p
            where p.id = :projectId and p.deletedAt is null
              and p.id in (select m.projectId from ProjectMember m where m.userId = :userId)
            """)
    Optional<Project> findOfMember(@Param("projectId") UUID projectId, @Param("userId") UUID userId);

    @Query("""
            select p from Project p
            where p.id = :projectId and p.deletedAt is null and p.clientId = :clientId
              and p.id in (select m.projectId from ProjectMember m
                           where m.userId = :userId and m.clientId = :clientId)
            """)
    Optional<Project> findOfClientMember(@Param("projectId") UUID projectId, @Param("userId") UUID userId,
                                         @Param("clientId") UUID clientId);

    @Query("""
            select new br.com.qwerty.portal.project.Membership(p.id, p.clientId, p.code, p.name, m.approver)
            from ProjectMember m join Project p on p.id = m.projectId
            where m.userId = :userId and p.deletedAt is null
            order by p.name
            """)
    List<Membership> findMembershipsOf(@Param("userId") UUID userId);
}
