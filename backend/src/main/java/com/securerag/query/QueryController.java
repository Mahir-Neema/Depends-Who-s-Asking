package com.securerag.query;

import com.securerag.auth.CurrentUserService;
import com.securerag.user.User;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class QueryController {

    public record QueryRequest(String question, List<ChatTurn> history) {}

    private final QueryService queryService;
    private final CurrentUserService currentUser;

    public QueryController(QueryService queryService, CurrentUserService currentUser) {
        this.queryService = queryService;
        this.currentUser = currentUser;
    }

    @PostMapping("/api/query")
    public QueryResult query(@RequestHeader(value = "X-User-Id", required = false) String userId,
                             @RequestBody QueryRequest request) {
        User user = currentUser.require(userId);
        if (request.question() == null || request.question().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "question is required");
        }
        if (request.history() == null || request.history().isEmpty()) {
            return queryService.answer(user.id(), request.question());
        }
        return queryService.answer(user.id(), request.question(), request.history());
    }
}
