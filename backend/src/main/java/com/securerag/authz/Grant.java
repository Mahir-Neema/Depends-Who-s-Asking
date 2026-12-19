package com.securerag.authz;

import java.util.Optional;

public record Grant(String subject, PermissionType permission) {

    public Optional<String> userId() {
        return Subjects.isUser(subject) ? Optional.of(Subjects.userId(subject)) : Optional.empty();
    }
}
