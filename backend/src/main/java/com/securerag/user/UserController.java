package com.securerag.user;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UserController {

    public record UserResponse(String id, String name, String role) {}

    private final UserRepository users;

    public UserController(UserRepository users) {
        this.users = users;
    }

    /** Open in the MVP: the demo UI's user switcher needs the user list (PRD §19). */
    @GetMapping("/api/users")
    public List<UserResponse> list() {
        return users.findAll().stream()
                .map(u -> new UserResponse(u.id(), u.name(), u.role()))
                .toList();
    }
}
