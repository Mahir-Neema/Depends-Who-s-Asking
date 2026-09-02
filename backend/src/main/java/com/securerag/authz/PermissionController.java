package com.securerag.authz;

import com.securerag.auth.CurrentUserService;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PermissionController {

    public record GrantRequest(String userId, String permission) {}
    public record PermissionRowResponse(String userId, String permission) {}

    private final PermissionService permissionService;
    private final CurrentUserService currentUser;

    public PermissionController(PermissionService permissionService, CurrentUserService currentUser) {
        this.permissionService = permissionService;
        this.currentUser = currentUser;
    }

    @PostMapping("/api/documents/{documentId}/permissions")
    public void grant(@RequestHeader(value = "X-User-Id", required = false) String actorId,
                      @PathVariable String documentId, @RequestBody GrantRequest request) {
        permissionService.grant(currentUser.require(actorId), documentId,
                request.userId(), PermissionType.valueOf(request.permission()));
    }

    @DeleteMapping("/api/documents/{documentId}/permissions/{userId}")
    public void revoke(@RequestHeader(value = "X-User-Id", required = false) String actorId,
                       @PathVariable String documentId, @PathVariable String userId) {
        permissionService.revoke(currentUser.require(actorId), documentId, userId);
    }

    @GetMapping("/api/documents/{documentId}/permissions")
    public List<PermissionRowResponse> list(
            @RequestHeader(value = "X-User-Id", required = false) String actorId,
            @PathVariable String documentId) {
        return permissionService.list(currentUser.require(actorId), documentId).stream()
                .map(g -> new PermissionRowResponse(g.userId(), g.permission().name()))
                .toList();
    }
}
