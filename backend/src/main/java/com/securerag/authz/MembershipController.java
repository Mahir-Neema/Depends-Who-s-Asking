package com.securerag.authz;

import com.securerag.auth.CurrentUserService;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Group and project membership (admin only). */
@RestController
public class MembershipController {

    public record MemberRequest(String subject) {}

    private final PermissionService permissionService;
    private final CurrentUserService currentUser;

    public MembershipController(PermissionService permissionService, CurrentUserService currentUser) {
        this.permissionService = permissionService;
        this.currentUser = currentUser;
    }

    @PostMapping("/api/{containerType:groups|projects}/{containerId}/members")
    public void add(@RequestHeader(value = "X-User-Id", required = false) String actorId,
                    @PathVariable String containerType, @PathVariable String containerId,
                    @RequestBody MemberRequest request) {
        permissionService.addMember(currentUser.require(actorId),
                container(containerType, containerId), request.subject());
    }

    @DeleteMapping(value = "/api/{containerType:groups|projects}/{containerId}/members", params = "subject")
    public void remove(@RequestHeader(value = "X-User-Id", required = false) String actorId,
                       @PathVariable String containerType, @PathVariable String containerId,
                       @RequestParam String subject) {
        permissionService.removeMember(currentUser.require(actorId),
                container(containerType, containerId), subject);
    }

    @GetMapping("/api/{containerType:groups|projects}/{containerId}/members")
    public List<String> list(@RequestHeader(value = "X-User-Id", required = false) String actorId,
                             @PathVariable String containerType, @PathVariable String containerId) {
        return permissionService.listMembers(currentUser.require(actorId),
                container(containerType, containerId));
    }

    private static String container(String containerType, String containerId) {
        return ("groups".equals(containerType) ? "group:" : "project:") + containerId;
    }
}
