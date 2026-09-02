package com.securerag.ai;

public interface LlmClient {

    String complete(String systemPrompt, String userMessage);
}
