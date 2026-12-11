package br.com.qwerty.portal.project;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, ProjectMemberId> {

    @Query("""
            select new br.com.qwerty.portal.project.MemberView(u.id, u.fullName, u.email, u.role, m.approver)
            from ProjectMember m join UserAccount u on u.id = m.userId
            where m.projectId = :projectId
            order by u.fullName
            """)
    List<MemberView> findMembersOf(@Param("projectId") UUID projectId);

    /** Remove a flag dos demais membros: so existe um aprovador designado por projeto. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update ProjectMember m set m.approver = false
            where m.projectId = :projectId and m.userId <> :userId and m.approver = true
            """)
    int clearOtherApprovers(@Param("projectId") UUID projectId, @Param("userId") UUID userId);
}
