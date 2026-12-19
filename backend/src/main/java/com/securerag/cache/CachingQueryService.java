package com.securerag.cache;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.securerag.ai.EmbeddingClient;
import com.securerag.ai.LlmClient;
import com.securerag.authz.AuthorizationService;
import com.securerag.chunk.ChunkRepository;
import com.securerag.query.ChatTurn;
import com.securerag.query.PromptBuilder;
import com.securerag.query.QueryDebug;
import com.securerag.query.QueryResult;
import com.securerag.query.QueryService;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Per-user query cache (PRD §22, §26.6). A cached entry was produced by the
 * permission-aware pipeline for this exact user; it is deleted on any
 * permission change affecting the user and expires quickly regardless.
 */
public class CachingQueryService extends QueryService {

    private static final Logger log = LoggerFactory.getLogger(CachingQueryService.class);

    private final StringRedisTemplate redis;
    private final VersionedKeys keys;
    private final ObjectMapper mapper;
    private final Duration ttl;

    public CachingQueryService(EmbeddingClient embeddings, AuthorizationService authz,
                               ChunkRepository chunks, LlmClient llm, PromptBuilder prompts, int topK,
                               StringRedisTemplate redis, ObjectMapper mapper, Duration ttl) {
        super(embeddings, authz, chunks, llm, prompts, topK);
        this.redis = redis;
        this.keys = new VersionedKeys(redis);
        this.mapper = mapper;
        this.ttl = ttl;
    }

    @Override
    public QueryResult answer(String userId, String question) {
        return answer(userId, question, List.of());
    }

    @Override
    public QueryResult answer(String userId, String question, List<ChatTurn> history) {
        List<ChatTurn> safeHistory = history == null ? List.of() : history;
        StringBuilder cacheInput = new StringBuilder(question.trim().toLowerCase(Locale.ROOT));
        for (ChatTurn turn : safeHistory) {
            cacheInput.append('|')
                    .append(turn.question() == null ? "" : turn.question().trim().toLowerCase(Locale.ROOT))
                    .append(':')
                    .append(turn.answer() == null ? "" : turn.answer().trim());
        }
        String hash = CachingEmbeddingClient.sha256(cacheInput.toString());
        String key = null;
        try {
            key = keys.key("query", userId, hash);
            String cached = redis.opsForValue().get(key);
            if (cached != null) {
                log.info("query cache_hit=true user_id={}", userId);
                return withCached(mapper.readValue(cached, QueryResult.class));
            }
        } catch (DataAccessException | JacksonException e) {
            log.warn("Query cache unavailable, bypassing ({})", e.getMessage());
            key = null;
        }

        QueryResult result = super.answer(userId, question, safeHistory);

        if (key != null) {
            try {
                redis.opsForValue().set(key, mapper.writeValueAsString(result), ttl);
                String index = keys.key("querykeys", userId);
                redis.opsForSet().add(index, key);
                redis.expire(index, ttl);
            } catch (DataAccessException | JacksonException e) {
                log.warn("Could not cache query result ({})", e.getMessage());
            }
        }
        return result;
    }

    @Override
    public void invalidateUser(String userId) {
        try {
            String index = keys.key("querykeys", userId);
            Set<String> members = redis.opsForSet().members(index);
            if (members != null && !members.isEmpty()) {
                redis.delete(members);
            }
            redis.delete(index);
        } catch (DataAccessException e) {
            log.warn("Redis unavailable during query invalidation ({})", e.getMessage());
        }
    }

    @Override
    public void invalidateAll() {
        try {
            keys.bump();
        } catch (DataAccessException e) {
            log.warn("Redis unavailable during query invalidateAll ({})", e.getMessage());
        }
    }

    private static QueryResult withCached(QueryResult r) {
        QueryDebug d = r.debug();
        return new QueryResult(r.answer(), r.sources(), new QueryDebug(
                d.requestId(), d.candidateChunks(), d.authorizedChunks(),
                d.retrievalMillis(), d.llmMillis(), true));
    }
}
