package com.securerag.query;

import com.securerag.chunk.RetrievedChunk;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class PromptBuilder {

    /** PRD §17: the model must answer only from the authorized context. */
    public static final String SYSTEM_PROMPT = """
            You are an enterprise assistant.

            Answer using only the authorized context provided below.
            Do not infer or disclose information that is not present
            in the authorized context. If the context does not contain
            the answer, say that you do not have access to that information.
            """;

    public String buildUserMessage(String question, List<RetrievedChunk> context) {
        StringBuilder sb = new StringBuilder("Authorized context:\n\n");
        for (RetrievedChunk chunk : context) {
            sb.append("[Source: ").append(chunk.documentName()).append("]\n")
              .append(chunk.content()).append("\n\n");
        }
        sb.append("Question: ").append(question);
        return sb.toString();
    }
}
