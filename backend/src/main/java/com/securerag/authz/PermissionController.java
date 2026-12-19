package com.securerag.authz;

import com.securerag.auth.CurrentUserService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class PermissionController {

    public record GrantRequest(String userId, String subject, String permission) {}
    public record PermissionRowResponse(String subject, String userId, String permission) {}

    private final PermissionService permissionService;
    private final CurrentUserService currentUser;

    public PermissionController(PermissionService permissionService, CurrentUserService currentUser) {
        this.permissionService = permissionService;
        this.currentUser = currentUser;
    }

    @PostMapping("/api/documents/{documentId}/permissions")
    public void grant(@RequestHeader(value = "X-User-Id", required = false) String actorId,
                      @PathVariable String documentId, @RequestBody GrantRequest request) {
        String subject = request.subject() != null ? request.subject()
                : request.userId() != null ? Subjects.user(request.userId()) : null;
        if (subject == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "userId or subject is required");
        }
        PermissionType permission;
        try {
            permission = PermissionType.valueOf(request.permission());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown permission: " + request.permission());
        }
        permissionService.grant(currentUser.require(actorId), documentId, subject, permission);
    }

    @DeleteMapping("/api/documents/{documentId}/permissions/{userId}")
    public void revokeUser(@RequestHeader(value = "X-User-Id", required = false) String actorId,
                           @PathVariable String documentId, @PathVariable String userId) {
        permissionService.revoke(currentUser.require(actorId), documentId, Subjects.user(userId));
    }

    @DeleteMapping(value = "/api/documents/{documentId}/permissions", params = "subject")
    public void revokeSubject(@RequestHeader(value = "X-User-Id", required = false) String actorId,
                              @PathVariable String documentId, @RequestParam String subject) {
        permissionService.revoke(currentUser.require(actorId), documentId, subject);
    }

    @GetMapping("/api/documents/{documentId}/permissions")
    public List<PermissionRowResponse> list(
            @RequestHeader(value = "X-User-Id", required = false) String actorId,
            @PathVariable String documentId) {
        return permissionService.list(currentUser.require(actorId), documentId).stream()
                .map(g -> new PermissionRowResponse(g.subject(), g.userId().orElse(null), g.permission().name()))
                .toList();
    }
}
