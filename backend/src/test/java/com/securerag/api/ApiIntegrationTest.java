package com.securerag.api;

import com.securerag.IntegrationTest;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class ApiIntegrationTest extends IntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;

    @BeforeEach
    void seedUsers() {
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
        users.save(new User("bob", "Bob", "bob@example.com", "USER", "tenant_1"));
    }

    private String uploadAsAdmin(String filename, String content) throws Exception {
        MvcResult result = mvc.perform(multipart("/api/documents")
                        .file(new MockMultipartFile("file", filename, "text/plain", content.getBytes()))
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"))
                .andReturn();
        return com.jayway.jsonpath.JsonPath.read(
                result.getResponse().getContentAsString(), "$.id");
    }

    @Test
    void listsAllUsers() throws Exception {
        mvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
    }

    @Test
    void missingUserHeaderIsUnauthorized() throws Exception {
        mvc.perform(post("/api/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"hi\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unknownUserIsUnauthorized() throws Exception {
        mvc.perform(get("/api/documents").header("X-User-Id", "mallory"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void nonAdminCanUpload() throws Exception {
        mvc.perform(multipart("/api/documents")
                        .file(new MockMultipartFile("file", "x.txt", "text/plain", "hi".getBytes()))
                        .header("X-User-Id", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("x.txt"));
    }

    @Test
    void documentListIsFilteredByAccess() throws Exception {
        String docId = uploadAsAdmin("q3.txt", "Q3 revenue was $42M.");

        mvc.perform(get("/api/documents").header("X-User-Id", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mvc.perform(post("/api/documents/" + docId + "/permissions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"alice\",\"permission\":\"VIEWER\"}")
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/documents").header("X-User-Id", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(docId));

        mvc.perform(get("/api/documents").header("X-User-Id", "admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void nonOwnerCannotGrantThemselvesAccess() throws Exception {
        String docId = uploadAsAdmin("secret.txt", "Top secret");

        mvc.perform(post("/api/documents/" + docId + "/permissions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"bob\",\"permission\":\"VIEWER\"}")
                        .header("X-User-Id", "bob"))
                .andExpect(status().isForbidden());
    }

    @Test
    void revokeRemovesAccess() throws Exception {
        String docId = uploadAsAdmin("q3.txt", "Q3 revenue was $42M.");
        mvc.perform(post("/api/documents/" + docId + "/permissions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"alice\",\"permission\":\"VIEWER\"}")
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/documents/" + docId + "/permissions/alice")
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/documents").header("X-User-Id", "alice"))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void queryEndpointReturnsAnswerSourcesAndDebug() throws Exception {
        String docId = uploadAsAdmin("q3.txt", "Q3 revenue was $42M.");
        mvc.perform(post("/api/documents/" + docId + "/permissions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"alice\",\"permission\":\"VIEWER\"}")
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Q3 revenue was $42M.\"}")
                        .header("X-User-Id", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").isNotEmpty())
                .andExpect(jsonPath("$.sources[0].documentId").value(docId))
                .andExpect(jsonPath("$.debug.authorizedChunks").value(1));
    }

    @Test
    void blankQuestionIsBadRequest() throws Exception {
        mvc.perform(post("/api/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"  \"}")
                        .header("X-User-Id", "alice"))
                .andExpect(status().isBadRequest());
    }
}
