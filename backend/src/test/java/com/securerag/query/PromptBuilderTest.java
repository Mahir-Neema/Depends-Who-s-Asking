package com.securerag.query;

import com.securerag.chunk.RetrievedChunk;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class PromptBuilderTest {

    private final PromptBuilder builder = new PromptBuilder();

    @Test
    void systemPromptRestrictsAnswersToAuthorizedContext() {
        assertTrue(PromptBuilder.SYSTEM_PROMPT.contains("only the authorized context"));
        assertTrue(PromptBuilder.SYSTEM_PROMPT.contains("Do not infer or disclose"));
    }

    @Test
    void userMessageContainsLabeledContextAndQuestion() {
        String message = builder.buildUserMessage("What was Q3 revenue?", List.of(
                new RetrievedChunk("c1", "doc_1", "Q3 Financials", "Revenue was $42M.", 0.1),
                new RetrievedChunk("c2", "doc_2", "Finance Summary", "Margins improved.", 0.2)));

        assertTrue(message.contains("[Source: Q3 Financials]"));
        assertTrue(message.contains("Revenue was $42M."));
        assertTrue(message.contains("[Source: Finance Summary]"));
        assertTrue(message.contains("Question: What was Q3 revenue?"));
    }
}
