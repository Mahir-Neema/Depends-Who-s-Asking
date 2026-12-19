package com.securerag.authz;

public class UnsupportedSubjectException extends RuntimeException {
    public UnsupportedSubjectException(String what) {
        super(what + " requires securerag.authz.backend=openfga");
    }
}
