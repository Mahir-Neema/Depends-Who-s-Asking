package com.securerag.config;

import com.securerag.authz.InvalidSubjectException;
import com.securerag.authz.UnsupportedSubjectException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler({InvalidSubjectException.class, UnsupportedSubjectException.class})
    public ResponseEntity<String> badSubject(RuntimeException e) {
        return ResponseEntity.badRequest().body(e.getMessage());
    }
}
