package com.securerag.security;

import com.securerag.ai.LlmClient;
import java.util.ArrayList;
import java.util.List;

/** Captures every prompt the pipeline sends, so tests can prove what the LLM saw. */
public class RecordingLlmClient implements LlmClient {

    public final List<String> prompts = new ArrayList<>();

    @Override
    public String complete(String systemPrompt, String userMessage) {
        prompts.add(systemPrompt + "\n" + userMessage);
        return "canned answer";
    }
}
