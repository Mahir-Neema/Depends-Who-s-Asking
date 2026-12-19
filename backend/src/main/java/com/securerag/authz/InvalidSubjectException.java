package com.securerag.authz;

public class InvalidSubjectException extends RuntimeException {
    public InvalidSubjectException(String subject) {
        super("Invalid subject: " + subject
                + " (expected user:<id>, group:<id>#member, project:<id>#member, or group:<id>/project:<id> for containers)");
    }
}
