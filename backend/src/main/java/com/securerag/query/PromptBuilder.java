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
            You may perform calculations, comparisons, formatting (such as JSON or Markdown tables),
            or hypothetical scenario analysis by combining facts present in the authorized context
            with explicit assumptions or parameters supplied by the user (for example, dividing
            authorized revenue by a user-assumed headcount), clearly stating which values came
            from the document and which were assumed by the user. Use plain text for math
            (avoid LaTeX syntax such as $$ or \\frac).
            Do not infer or disclose information that is not present
            in the authorized context. If the context does not contain
            the relevant facts needed to answer, say that you do not have access to that information.
            """;

    public String buildUserMessage(String question, List<RetrievedChunk> context) {
        return buildUserMessage(question, context, List.of());
    }

    public String buildUserMessage(String question, List<RetrievedChunk> context, List<ChatTurn> history) {
        StringBuilder sb = new StringBuilder("Authorized context:\n\n");
        for (RetrievedChunk chunk : context) {
            sb.append("[Source: ").append(chunk.documentName()).append("]\n")
              .append(chunk.content()).append("\n\n");
        }
        if (history != null && !history.isEmpty()) {
            sb.append("Recent conversation (use only to resolve follow-up intent; still answer strictly from the authorized context above):\n");
            int start = Math.max(0, history.size() - 6);
            for (int i = start; i < history.size(); i++) {
                ChatTurn turn = history.get(i);
                if (turn.question() != null && !turn.question().isBlank()) {
                    sb.append("User: ").append(turn.question()).append("\n");
                }
                if (turn.answer() != null && !turn.answer().isBlank()) {
                    sb.append("Assistant: ").append(turn.answer()).append("\n");
                }
            }
            sb.append("\n");
        }
        sb.append("Question: ").append(question);
        return sb.toString();
    }

    public String buildRetrievalQuery(String question, List<ChatTurn> history) {
        if (history == null || history.isEmpty()) {
            return question;
        }
        StringBuilder sb = new StringBuilder();
        int start = Math.max(0, history.size() - 3);
        for (int i = start; i < history.size(); i++) {
            String prevQ = history.get(i).question();
            if (prevQ != null && !prevQ.isBlank()) {
                sb.append(prevQ.trim()).append('\n');
            }
        }
        sb.append(question);
        return sb.toString();
    }
}
