package com.securerag.query;

import com.securerag.ai.EmbeddingClient;
import com.securerag.ai.LlmClient;
import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionType;
import com.securerag.chunk.ChunkRepository;
import com.securerag.chunk.RetrievedChunk;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class QueryServiceTest {

    @Mock EmbeddingClient embeddings;
    @Mock AuthorizationService authz;
    @Mock ChunkRepository chunks;
    @Mock LlmClient llm;

    QueryService service;

    @BeforeEach
    void setUp() {
        service = new QueryService(embeddings, authz, chunks, llm, new PromptBuilder(), 10);
    }

    @Test
    void postFilterRecheckDropsChunksWhosePermissionDisappeared() {
        when(embeddings.embedOne("q")).thenReturn(new float[]{1f});
        when(authz.listAccessibleDocumentIds("alice")).thenReturn(Set.of("doc_1", "doc_2"));
        when(chunks.searchAuthorized(any(), eq(Set.of("doc_1", "doc_2")), eq(10))).thenReturn(List.of(
                new RetrievedChunk("c1", "doc_1", "Doc 1", "allowed content", 0.1),
                new RetrievedChunk("c2", "doc_2", "Doc 2", "revoked content", 0.2)));
        when(authz.checkPermission("alice", "doc_1", PermissionType.VIEWER)).thenReturn(true);
        when(authz.checkPermission("alice", "doc_2", PermissionType.VIEWER)).thenReturn(false);
        when(llm.complete(anyString(), anyString())).thenReturn("the answer");

        QueryResult result = service.answer("alice", "q");

        ArgumentCaptor<String> userMessage = ArgumentCaptor.forClass(String.class);
        verify(llm).complete(anyString(), userMessage.capture());
        assertTrue(userMessage.getValue().contains("allowed content"));
        assertFalse(userMessage.getValue().contains("revoked content"),
                "revoked chunk leaked into the LLM prompt");
        assertEquals(List.of(new Source("doc_1", "Doc 1")), result.sources());
        assertEquals("the answer", result.answer());
        assertEquals(2, result.debug().candidateChunks());
        assertEquals(1, result.debug().authorizedChunks());
    }

    @Test
    void neverCallsLlmWhenNothingIsAuthorized() {
        when(embeddings.embedOne("q")).thenReturn(new float[]{1f});
        when(authz.listAccessibleDocumentIds("bob")).thenReturn(Set.of());
        when(chunks.searchAuthorized(any(), eq(Set.of()), eq(10))).thenReturn(List.of());

        QueryResult result = service.answer("bob", "q");

        verifyNoInteractions(llm);
        assertEquals(QueryService.NO_ACCESS_ANSWER, result.answer());
        assertTrue(result.sources().isEmpty());
    }

    @Test
    void followUpHistoryContextualizesRetrievalAndPromptWhileEnforcingAuthz() {
        List<ChatTurn> history = List.of(new ChatTurn("What is our Q3 revenue?", "Total revenue was $42M."));
        when(embeddings.embedOne("What is our Q3 revenue?\ngive me in table format"))
                .thenReturn(new float[]{1f});
        when(authz.listAccessibleDocumentIds("alice")).thenReturn(Set.of("doc_1"));
        when(chunks.searchAuthorized(any(), eq(Set.of("doc_1")), eq(10))).thenReturn(List.of(
                new RetrievedChunk("c1", "doc_1", "Q3 Financials", "Total revenue: $42M", 0.1)));
        when(authz.checkPermission("alice", "doc_1", PermissionType.VIEWER)).thenReturn(true);
        when(llm.complete(anyString(), anyString())).thenReturn("| Metric | Value |\n|---|---|\n| Revenue | $42M |");

        QueryResult result = service.answer("alice", "give me in table format", history);

        ArgumentCaptor<String> userMessage = ArgumentCaptor.forClass(String.class);
        verify(llm).complete(anyString(), userMessage.capture());
        assertTrue(userMessage.getValue().contains("What is our Q3 revenue?"));
        assertTrue(userMessage.getValue().contains("give me in table format"));
        assertTrue(result.answer().contains("| Revenue | $42M |"));
    }

    @Test
    void historyDoesNotBypassRevokedAccess() {
        List<ChatTurn> history = List.of(new ChatTurn("What is our Q3 revenue?", "Total revenue was $42M."));
        when(embeddings.embedOne("What is our Q3 revenue?\ngive me in table format"))
                .thenReturn(new float[]{1f});
        when(authz.listAccessibleDocumentIds("alice")).thenReturn(Set.of());
        when(chunks.searchAuthorized(any(), eq(Set.of()), eq(10))).thenReturn(List.of());

        QueryResult result = service.answer("alice", "give me in table format", history);

        verifyNoInteractions(llm);
        assertEquals(QueryService.NO_ACCESS_ANSWER, result.answer());
    }

    @Test
    void omitsSourcesWhenLlmRefusesOutOfScopeQuestion() {
        when(embeddings.embedOne("say happy birthday")).thenReturn(new float[]{1f});
        when(authz.listAccessibleDocumentIds("alice")).thenReturn(Set.of("doc_1"));
        when(chunks.searchAuthorized(any(), eq(Set.of("doc_1")), eq(10))).thenReturn(List.of(
                new RetrievedChunk("c1", "doc_1", "q3-financials.txt", "Total revenue $42M", 0.5)));
        when(authz.checkPermission("alice", "doc_1", PermissionType.VIEWER)).thenReturn(true);
        when(llm.complete(anyString(), anyString())).thenReturn("I do not have access to that information.");

        QueryResult result = service.answer("alice", "say happy birthday");

        assertTrue(result.sources().isEmpty(), "Refusal responses should not cite unrelated sources");
        assertEquals(1, result.debug().authorizedChunks());
    }
}
