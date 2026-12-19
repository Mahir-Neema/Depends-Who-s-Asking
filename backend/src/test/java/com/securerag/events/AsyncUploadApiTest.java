package com.securerag.events;

import com.securerag.IntegrationTest;
import com.securerag.authz.PermissionRepository;
import com.securerag.authz.PermissionType;
import com.securerag.ingest.IngestionHandler;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@Import(RecordingPublisherTestConfig.class)
class AsyncUploadApiTest extends IntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PermissionRepository permissions;
    @Autowired RecordingEventPublisher publisher;
    @Autowired IngestionHandler handler;

    @BeforeEach
    void seed() {
        publisher.events.clear();
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
    }

    private String upload(String filename, String content) throws Exception {
        MvcResult result = mvc.perform(multipart("/api/documents")
                        .file(new MockMultipartFile("file", filename, "text/plain", content.getBytes()))
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk())
                .andReturn();
        return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    @Test
    void uploadReturnsPendingAndPublishesOneEvent() throws Exception {
        String docId = upload("q3.txt", "Q3 revenue was $42M.");
        assertEquals(1, publisher.events.size());
        assertEquals(docId, publisher.events.get(0).documentId());
        assertEquals("tenant_1", publisher.events.get(0).tenantId());

        mvc.perform(get("/api/documents/" + docId).header("X-User-Id", "admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void documentStatusIsOnlyVisibleToAdminsAndReaders() throws Exception {
        String docId = upload("q3.txt", "Q3 revenue was $42M.");

        mvc.perform(get("/api/documents/" + docId).header("X-User-Id", "alice"))
                .andExpect(status().isNotFound());

        permissions.upsert("alice", docId, PermissionType.VIEWER);
        mvc.perform(get("/api/documents/" + docId).header("X-User-Id", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(docId));

        mvc.perform(get("/api/documents/doc_nope").header("X-User-Id", "admin"))
                .andExpect(status().isNotFound());
    }

    @Test
    void readyDocumentsStayQueryableWhileOthersArePending() throws Exception {
        String readyId = upload("q3.txt", "Q3 revenue was $42M.");
        handler.handle(publisher.events.get(0));
        permissions.upsert("alice", readyId, PermissionType.VIEWER);
        upload("roadmap.txt", "Roadmap for Q4.");

        mvc.perform(post("/api/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Q3 revenue was $42M.\"}")
                        .header("X-User-Id", "alice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sources[0].documentId").value(readyId));
    }
}
