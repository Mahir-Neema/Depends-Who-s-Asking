package com.securerag.query;

import com.securerag.ai.EmbeddingClient;
import com.securerag.ai.LlmClient;
import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionType;
import com.securerag.chunk.ChunkRepository;
import com.securerag.chunk.RetrievedChunk;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * The permission-aware query pipeline (PRD §15). Pre-filtering constrains the
 * vector search to authorized documents; the per-chunk recheck is defense in
 * depth (PRD §16). Unauthorized content never reaches the LLM prompt.
 */
@Service
public class QueryService {

    public static final String NO_ACCESS_ANSWER =
            "I couldn't find an answer in the documents you have access to.";

    private static final Logger log = LoggerFactory.getLogger(QueryService.class);

    private final EmbeddingClient embeddings;
    private final AuthorizationService authz;
    private final ChunkRepository chunks;
    private final LlmClient llm;
    private final PromptBuilder prompts;
    private final int topK;

    public QueryService(EmbeddingClient embeddings, AuthorizationService authz,
                        ChunkRepository chunks, LlmClient llm, PromptBuilder prompts,
                        @Value("${securerag.top-k:10}") int topK) {
        this.embeddings = embeddings;
        this.authz = authz;
        this.chunks = chunks;
        this.llm = llm;
        this.prompts = prompts;
        this.topK = topK;
    }

    public QueryResult answer(String userId, String question) {
        return answer(userId, question, List.of());
    }

    public QueryResult answer(String userId, String question, List<ChatTurn> history) {
        String requestId = UUID.randomUUID().toString();
        long start = System.currentTimeMillis();
        List<ChatTurn> safeHistory = history == null ? List.of() : history;

        String retrievalQuery = prompts.buildRetrievalQuery(question, safeHistory);
        float[] queryVector = embeddings.embedOne(retrievalQuery);
        Set<String> allowedDocuments = authz.listAccessibleDocumentIds(userId);
        List<RetrievedChunk> candidates = chunks.searchAuthorized(queryVector, allowedDocuments, topK);
        List<RetrievedChunk> authorized = candidates.stream()
                .filter(c -> authz.checkPermission(userId, c.documentId(), PermissionType.VIEWER))
                .toList();
        long retrievalMillis = System.currentTimeMillis() - start;

        if (authorized.isEmpty()) {
            log.info("query request_id={} user_id={} allowed_docs={} candidates={} authorized=0 "
                            + "retrieval_ms={} llm_ms=0",
                    requestId, userId, allowedDocuments.size(), candidates.size(), retrievalMillis);
            return new QueryResult(NO_ACCESS_ANSWER, List.of(),
                    new QueryDebug(requestId, candidates.size(), 0, retrievalMillis, 0, false));
        }

        long llmStart = System.currentTimeMillis();
        String userMessage = safeHistory.isEmpty()
                ? prompts.buildUserMessage(question, authorized)
                : prompts.buildUserMessage(question, authorized, safeHistory);
        String answer = llm.complete(PromptBuilder.SYSTEM_PROMPT, userMessage);
        long llmMillis = System.currentTimeMillis() - llmStart;

        List<Source> sources = isRefusal(answer)
                ? List.of()
                : authorized.stream()
                        .map(c -> new Source(c.documentId(), c.documentName()))
                        .distinct()
                        .toList();

        log.info("query request_id={} user_id={} allowed_docs={} candidates={} authorized={} "
                        + "retrieval_ms={} llm_ms={}",
                requestId, userId, allowedDocuments.size(), candidates.size(), authorized.size(),
                retrievalMillis, llmMillis);
        return new QueryResult(answer, sources,
                new QueryDebug(requestId, candidates.size(), authorized.size(), retrievalMillis, llmMillis, false));
    }

    private static boolean isRefusal(String answer) {
        if (answer == null) {
            return false;
        }
        return answer.contains("I do not have access to that information.")
                || answer.contains(NO_ACCESS_ANSWER);
    }

    /** Hooks for the query cache; no-ops in the base service. */
    public void invalidateUser(String userId) {
    }

    public void invalidateAll() {
    }
}
