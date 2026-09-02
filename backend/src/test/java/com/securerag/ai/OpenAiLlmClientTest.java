package com.securerag.ai;

import com.securerag.config.OpenAiProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenAiLlmClientTest {

    @Test
    void sendsSystemAndUserMessagesAndReturnsAssistantContent() {
        OpenAiProperties props = new OpenAiProperties(
                "sk-test", "text-embedding-3-small", "gpt-4o-mini", "https://api.openai.com/v1");
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.model").value("gpt-4o-mini"))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[0].content").value("sys"))
                .andExpect(jsonPath("$.messages[1].role").value("user"))
                .andExpect(jsonPath("$.messages[1].content").value("hi"))
                .andRespond(withSuccess("""
                        {"choices":[{"message":{"role":"assistant","content":"hello there"}}]}
                        """, MediaType.APPLICATION_JSON));

        OpenAiLlmClient client = new OpenAiLlmClient(props, builder);
        assertEquals("hello there", client.complete("sys", "hi"));
        server.verify();
    }
}
