package com.securerag.cache;

import com.securerag.IntegrationTest;
import com.securerag.authz.AuthorizationService;
import com.securerag.query.QueryService;
import com.securerag.security.RecordingAiTestConfig;
import com.securerag.security.RecordingLlmClient;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@Import(RecordingAiTestConfig.class)
@TestPropertySource(properties = "securerag.redis.enabled=true")
class CacheSecurityTest extends IntegrationTest {

    static final String Q3_CANARY = "CANARY-REVENUE-42M";

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.url",
                () -> "redis://" + RedisTestSupport.REDIS.getHost() + ":" + RedisTestSupport.REDIS.getMappedPort(6379));
    }

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired RecordingLlmClient llm;
    @Autowired AuthorizationService authz;
    @Autowired QueryService queryService;
    @Autowired StringRedisTemplate redis;

    String q3DocId;

    @BeforeEach
    void seed() throws Exception {
        RedisTestSupport.flush(redis);
        llm.prompts.clear();
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
        users.save(new User("bob", "Bob", "bob@example.com", "USER", "tenant_1"));

        MvcResult upload = mvc.perform(multipart("/api/documents")
                        .file(new MockMultipartFile("file", "q3.txt", "text/plain",
                                ("Q3 report. Revenue " + Q3_CANARY + ".").getBytes()))
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk()).andReturn();
        q3DocId = com.jayway.jsonpath.JsonPath.read(upload.getResponse().getContentAsString(), "$.id");

        mvc.perform(post("/api/documents/" + q3DocId + "/permissions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"alice\",\"permission\":\"VIEWER\"}")
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk());
        llm.prompts.clear();
    }

    private MvcResult query(String userId) throws Exception {
        return mvc.perform(post("/api/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What were the Q3 results?\"}")
                        .header("X-User-Id", userId))
                .andExpect(status().isOk()).andReturn();
    }

    @Test
    void cachingBeansAreWired() {
        assertInstanceOf(CachingAuthorizationService.class, authz);
        assertInstanceOf(CachingQueryService.class, queryService);
    }

    @Test
    void repeatedQueryIsServedFromCacheWithoutCallingTheLlm() throws Exception {
        query("alice");
        assertEquals(1, llm.prompts.size());
        MvcResult second = query("alice");
        assertEquals(1, llm.prompts.size(), "second identical query must not reach the LLM");
        assertTrue(second.getResponse().getContentAsString().contains("\"cached\":true"));
    }

    @Test
    void aliceCachedAnswerIsNeverServedToBob() throws Exception {
        query("alice");
        assertTrue(llm.prompts.stream().anyMatch(p -> p.contains(Q3_CANARY)));

        llm.prompts.clear();
        MvcResult bob = query("bob");
        assertFalse(llm.prompts.stream().anyMatch(p -> p.contains(Q3_CANARY)),
                "SECURITY FAILURE: Bob's query reached the LLM with Alice's restricted context");
        assertEquals(QueryService.NO_ACCESS_ANSWER,
                com.jayway.jsonpath.JsonPath.read(bob.getResponse().getContentAsString(), "$.answer"));
        assertFalse(bob.getResponse().getContentAsString().contains("\"cached\":true"),
                "SECURITY FAILURE: Bob received a cached result");
    }

    @Test
    void revokeInvalidatesCachedAccessImmediately() throws Exception {
        query("alice");
        assertEquals(1, llm.prompts.size());

        mvc.perform(delete("/api/documents/" + q3DocId + "/permissions/alice")
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk());

        llm.prompts.clear();
        MvcResult after = query("alice");
        assertTrue(llm.prompts.isEmpty(), "no authorized context => no LLM call");
        assertEquals(QueryService.NO_ACCESS_ANSWER,
                com.jayway.jsonpath.JsonPath.read(after.getResponse().getContentAsString(), "$.answer"));
        assertFalse(after.getResponse().getContentAsString().contains("\"cached\":true"),
                "SECURITY FAILURE: revoked user served a cached answer");
    }
}
