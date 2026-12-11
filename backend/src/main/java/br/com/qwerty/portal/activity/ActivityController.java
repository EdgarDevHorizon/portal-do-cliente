package br.com.qwerty.portal.activity;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.com.qwerty.portal.project.Project;
import br.com.qwerty.portal.project.ProjectAccessService;
import br.com.qwerty.portal.security.AuthenticatedUser;

/** Feed de atividades do projeto. O cliente recebe so os eventos marcados como visiveis a ele. */
@RestController
@RequestMapping("/api/v1/projects/{projectId}/activity")
public class ActivityController {

    private final ProjectAccessService access;
    private final ActivityFeedService feed;

    public ActivityController(ProjectAccessService access, ActivityFeedService feed) {
        this.access = access;
        this.feed = feed;
    }

    @GetMapping
    public List<ActivityResponse> list(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID projectId,
                                       @RequestParam(defaultValue = "30") int limit) {
        Project project = access.requireVisible(user, projectId);
        return feed.list(project, user.isClientUser(), limit).stream().map(ActivityResponse::of).toList();
    }

    public record ActivityResponse(String id, String type, String summary, String actorName, Instant occurredAt,
                                   Map<String, Object> data) {
        static ActivityResponse of(ActivityEventDocument e) {
            return new ActivityResponse(e.getId(), e.getType(), e.getSummary(), e.getActorName(), e.getOccurredAt(),
                    e.getData() == null ? Map.of() : e.getData());
        }
    }
}
