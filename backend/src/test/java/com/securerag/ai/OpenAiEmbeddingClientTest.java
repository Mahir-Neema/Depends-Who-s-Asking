package com.securerag.ai;

import com.securerag.config.OpenAiProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenAiEmbeddingClientTest {

    @Test
    void sendsModelAndInputAndParsesVectorsInIndexOrder() {
        OpenAiProperties props = new OpenAiProperties(
                "sk-test", "text-embedding-3-small", "gpt-4o-mini", "https://api.openai.com/v1");
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo("https://api.openai.com/v1/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer sk-test"))
                .andExpect(jsonPath("$.model").value("text-embedding-3-small"))
                .andExpect(jsonPath("$.input[0]").value("hello"))
                .andExpect(jsonPath("$.input[1]").value("world"))
                .andRespond(withSuccess("""
                        {"data":[
                          {"index":1,"embedding":[0.3,0.4]},
                          {"index":0,"embedding":[0.1,0.2]}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        OpenAiEmbeddingClient client = new OpenAiEmbeddingClient(props, builder);
        List<float[]> out = client.embed(List.of("hello", "world"));

        assertArrayEquals(new float[]{0.1f, 0.2f}, out.get(0), 1e-6f);
        assertArrayEquals(new float[]{0.3f, 0.4f}, out.get(1), 1e-6f);
        server.verify();
    }
}
