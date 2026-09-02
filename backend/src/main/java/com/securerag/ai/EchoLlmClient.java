package com.securerag.ai;

/**
 * No-key fallback. It only ever sees context that already passed authorization,
 * so echoing it back is safe and makes the permissions demo visible without an
 * OpenAI API key.
 */
public class EchoLlmClient implements LlmClient {

    @Override
    public String complete(String systemPrompt, String userMessage) {
        return "(no OPENAI_API_KEY set — echoing the authorized context instead of a generated answer)\n\n"
                + userMessage;
    }
}
