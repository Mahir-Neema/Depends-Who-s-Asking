package com.securerag.user;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class UserController {

    public record UserResponse(String id, String name, String role) {}
    public record CreateUserRequest(String id, String name, String email, String role) {}

    private final UserRepository users;

    public UserController(UserRepository users) {
        this.users = users;
    }

    @GetMapping("/api/users")
    public List<UserResponse> list() {
        return users.findAll().stream()
                .map(u -> new UserResponse(u.id(), u.name(), u.role()))
                .toList();
    }

    @PostMapping("/api/users")
    public UserResponse create(@RequestBody CreateUserRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User ID is required");
        }
        if (req.name() == null || req.name().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User name is required");
        }
        if (users.findById(req.id()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "User already exists");
        }
        String role = (req.role() != null && !req.role().isBlank()) ? req.role().toUpperCase() : "USER";
        String email = (req.email() != null && !req.email().isBlank()) ? req.email() : req.id() + "@example.com";
        users.save(new User(req.id(), req.name(), email, role, "tenant_1"));
        return new UserResponse(req.id(), req.name(), role);
    }
}
