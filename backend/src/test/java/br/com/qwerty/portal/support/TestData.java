package br.com.qwerty.portal.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import br.com.qwerty.portal.deliverable.Deliverable;
import br.com.qwerty.portal.deliverable.DeliverableRepository;
import br.com.qwerty.portal.deliverable.DeliverableVersion;
import br.com.qwerty.portal.deliverable.DeliverableVersion.Media;
import br.com.qwerty.portal.deliverable.MediaKind;
import br.com.qwerty.portal.deliverable.ProcessingStatus;
import br.com.qwerty.portal.deliverable.VersionRepository;
import br.com.qwerty.portal.identity.UserAccount;
import br.com.qwerty.portal.identity.UserRepository;
import br.com.qwerty.portal.identity.UserRole;
import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.project.ProjectMember;
import br.com.qwerty.portal.project.ProjectMemberRepository;
import br.com.qwerty.portal.project.ProjectRepository;
import br.com.qwerty.portal.project.ServiceType;
import br.com.qwerty.portal.tenancy.Client;
import br.com.qwerty.portal.tenancy.ClientRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Cria dados de teste direto nos repositorios e obtem tokens pelo endpoint real de login. */
@TestComponent
public class TestData {

    public static final String PASSWORD = "senha-forte-de-teste";

    private final ClientRepository clients;
    private final UserRepository users;
    private final ProjectRepository projects;
    private final ProjectMemberRepository members;
    private final PasswordEncoder passwordEncoder;
    private final MockMvc mvc;
    private final ObjectMapper json;
    private final DeliverableRepository deliverables;
    private final VersionRepository versions;
    private final TransactionTemplate tx;

    public TestData(ClientRepository clients, UserRepository users, ProjectRepository projects,
                    ProjectMemberRepository members, PasswordEncoder passwordEncoder, MockMvc mvc,
                    ObjectMapper json, DeliverableRepository deliverables, VersionRepository versions,
                    PlatformTransactionManager txManager) {
        this.deliverables = deliverables;
        this.versions = versions;
        this.tx = new TransactionTemplate(txManager);
        this.clients = clients;
        this.users = users;
        this.projects = projects;
        this.members = members;
        this.passwordEncoder = passwordEncoder;
        this.mvc = mvc;
        this.json = json;
    }

    public static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    public Client client(String name) {
        return clients.save(new Client(unique(name), null, null, null, null));
    }

    public UserAccount admin() {
        return users.save(UserAccount.staff(unique("admin") + "@qwerty.test", "Admin",
                passwordEncoder.encode(PASSWORD), UserRole.ADMIN));
    }

    public UserAccount staff() {
        return users.save(UserAccount.staff(unique("staff") + "@qwerty.test", "Equipe",
                passwordEncoder.encode(PASSWORD), UserRole.STAFF));
    }

    public UserAccount clientUser(Client client) {
        return users.save(UserAccount.clientUser(unique("cliente") + "@empresa.test", "Usuario Cliente",
                passwordEncoder.encode(PASSWORD), client.getId()));
    }

    public Project project(Client client) {
        return projects.save(new Project(client.getId(), unique("QW"), unique("Projeto"), null, ServiceType.VIDEO,
                null, null, null, null));
    }

    public void link(Project project, UserAccount user, boolean approver) {
        members.save(new ProjectMember(project, user, approver, null));
    }

    public Deliverable deliverable(Project project, MediaKind kind) {
        return deliverables.save(new Deliverable(project.getClientId(), project.getId(), null, unique("Entrega"),
                null, kind, null, null));
    }

    /**
     * Versao criada direto no banco (sem arquivo), para testes que nao dependem do upload.
     * published = true publica como versao atual do entregavel.
     */
    public DeliverableVersion version(Deliverable deliverable, UserAccount uploader, boolean published) {
        return tx.execute(status -> {
            Deliverable d = deliverables.findById(deliverable.getId()).orElseThrow();
            int number = versions.maxVersionNumber(d.getId()) + 1;
            Media media = d.getMediaKind() == MediaKind.VIDEO ? new Media(60_000L, 24.0, 1920, 1080)
                    : new Media(null, null, 1600, 900);
            DeliverableVersion v = versions.save(new DeliverableVersion(UUID.randomUUID(), d, number,
                    ProcessingStatus.READY, "local", "clients/teste/" + UUID.randomUUID() + ".bin", null,
                    "arquivo.bin", d.getMediaKind() == MediaKind.VIDEO ? "video/mp4" : "image/png", 10,
                    "b".repeat(64), media, null, uploader.getId()));
            if (published) {
                if (d.getCurrentVersionId() != null) {
                    versions.findById(d.getCurrentVersionId()).ifPresent(DeliverableVersion::supersede);
                }
                v.publish(uploader.getId(), java.time.Instant.now());
                d.publish(v.getId());
            }
            return v;
        });
    }

    public String tokenFor(UserAccount user) throws Exception {
        String body = json.writeValueAsString(java.util.Map.of("email", user.getEmail(), "password", PASSWORD));
        // IP aleatorio: o limite de login por IP nao deve interferir nos demais testes.
        String ip = "10." + (int) (Math.random() * 250) + "." + (int) (Math.random() * 250) + "."
                + (1 + (int) (Math.random() * 250));
        String response = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .with(r -> {
                            r.setRemoteAddr(ip);
                            return r;
                        })
                        .content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode node = json.readTree(response);
        return node.get("accessToken").asString();
    }

    public static String bearer(String token) {
        return "Bearer " + token;
    }
}
