package com.securerag.security;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration
public class RecordingAiTestConfig {

    @Bean
    @Primary
    public RecordingLlmClient recordingLlmClient() {
        return new RecordingLlmClient();
    }
}
