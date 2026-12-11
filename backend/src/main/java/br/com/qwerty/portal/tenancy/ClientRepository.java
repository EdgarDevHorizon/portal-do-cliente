package br.com.qwerty.portal.tenancy;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClientRepository extends JpaRepository<Client, UUID> {

    Optional<Client> findByIdAndDeletedAtIsNull(UUID id);

    List<Client> findAllByDeletedAtIsNullOrderByNameAsc();

    boolean existsByCnpj(String cnpj);

    /** Clientes dos projetos em que um membro da equipe (STAFF) foi incluido. */
    @Query("""
            select distinct c from Client c
            where c.deletedAt is null
              and c.id in (select m.clientId from ProjectMember m where m.userId = :userId)
            order by c.name
            """)
    List<Client> findAllWithProjectsOfMember(@Param("userId") UUID userId);

    @Query("""
            select count(m) > 0 from ProjectMember m
            where m.userId = :userId and m.clientId = :clientId
            """)
    boolean memberHasProjectOfClient(@Param("userId") UUID userId, @Param("clientId") UUID clientId);
}
