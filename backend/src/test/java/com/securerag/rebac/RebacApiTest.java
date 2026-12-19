package com.securerag.rebac;

import com.securerag.IntegrationTest;
import com.securerag.authz.AuthorizationService;
import com.securerag.authz.PermissionType;
import com.securerag.fga.OpenFgaAuthorizationService;
import com.securerag.fga.OpenFgaTestSupport;
import com.securerag.user.User;
import com.securerag.user.UserRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@TestPropertySource(properties = "securerag.authz.backend=openfga")
class RebacApiTest extends IntegrationTest {

    static final String STORE = "test-" + UUID.randomUUID();

    @DynamicPropertySource
    static void openFgaProperties(DynamicPropertyRegistry registry) {
        registry.add("securerag.openfga.url", OpenFgaTestSupport::url);
        registry.add("securerag.openfga.store-name", () -> STORE);
    }

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired @Qualifier("baseAuthorizationService") AuthorizationService authz;

    String group;

    @BeforeEach
    void seed() {
        group = "finance-" + UUID.randomUUID().toString().substring(0, 8);
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
        users.save(new User("bob", "Bob", "bob@example.com", "USER", "tenant_1"));
    }

    String upload(String filename, String content) throws Exception {
        MvcResult result = mvc.perform(multipart("/api/documents")
                        .file(new MockMultipartFile("file", filename, "text/plain", content.getBytes()))
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk()).andReturn();
        return com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    void addMember(String containerType, String id, String subject, String actor, int expected) throws Exception {
        mvc.perform(post("/api/" + containerType + "/" + id + "/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"" + subject + "\"}")
                        .header("X-User-Id", actor))
                .andExpect(status().is(expected));
    }

    void grant(String docId, String body, String actor, int expected) throws Exception {
        mvc.perform(post("/api/documents/" + docId + "/permissions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .header("X-User-Id", actor))
                .andExpect(status().is(expected));
    }

    @Test
    void openFgaBackendIsWiredAndOwnerIsRegisteredOnUpload() throws Exception {
        assertInstanceOf(OpenFgaAuthorizationService.class, authz);
        String docId = upload("q3.txt", "Q3 revenue was $42M.");
        assertTrue(authz.checkPermission("admin", docId, PermissionType.OWNER));
        mvc.perform(get("/api/documents/" + docId + "/permissions").header("X-User-Id", "admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].subject").value("user:admin"))
                .andExpect(jsonPath("$[0].userId").value("admin"))
                .andExpect(jsonPath("$[0].permission").value("OWNER"));
    }

    @Test
    void groupGrantGivesMembersAccessAndRemovalRevokesIt() throws Exception {
        String docId = upload("q3.txt", "Q3 revenue was $42M.");
        addMember("groups", group, "user:alice", "admin", 200);
        grant(docId, "{\"subject\":\"group:" + group + "#member\",\"permission\":\"VIEWER\"}", "admin", 200);

        mvc.perform(get("/api/documents").header("X-User-Id", "alice"))
                .andExpect(jsonPath("$[0].id").value(docId));
        mvc.perform(get("/api/documents").header("X-User-Id", "bob"))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/documents/" + docId + "/permissions").header("X-User-Id", "admin"))
                .andExpect(jsonPath("$[?(@.subject == 'group:" + group + "#member')].userId").value((String) null));

        mvc.perform(delete("/api/groups/" + group + "/members")
                        .param("subject", "user:alice").header("X-User-Id", "admin"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/documents").header("X-User-Id", "alice"))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void projectEditorImpliesViewerAndSubjectRevokeWorks() throws Exception {
        String docId = upload("roadmap.txt", "Roadmap for Q4.");
        addMember("projects", "apollo", "user:bob", "admin", 200);
        grant(docId, "{\"subject\":\"project:apollo#member\",\"permission\":\"EDITOR\"}", "admin", 200);
        assertTrue(authz.checkPermission("bob", docId, PermissionType.VIEWER));
        assertTrue(authz.checkPermission("bob", docId, PermissionType.EDITOR));

        mvc.perform(delete("/api/documents/" + docId + "/permissions")
                        .param("subject", "project:apollo#member").header("X-User-Id", "admin"))
                .andExpect(status().isOk());
        assertTrue(!authz.checkPermission("bob", docId, PermissionType.VIEWER));
    }

    @Test
    void userIdGrantsStillWorkAndListMembers() throws Exception {
        String docId = upload("q3.txt", "Q3 revenue was $42M.");
        grant(docId, "{\"userId\":\"alice\",\"permission\":\"VIEWER\"}", "admin", 200);
        assertTrue(authz.checkPermission("alice", docId, PermissionType.VIEWER));
        mvc.perform(delete("/api/documents/" + docId + "/permissions/alice").header("X-User-Id", "admin"))
                .andExpect(status().isOk());
        assertTrue(!authz.checkPermission("alice", docId, PermissionType.VIEWER));

        addMember("groups", group, "user:alice", "admin", 200);
        mvc.perform(get("/api/groups/" + group + "/members").header("X-User-Id", "admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("user:alice"));
    }

    @Test
    void nonAdminsCannotManageMembershipAndBadSubjectsAre400() throws Exception {
        addMember("groups", group, "user:bob", "bob", 403);
        addMember("groups", group, "group:other#member", "admin", 400);   // groups accept users only
        addMember("groups", group, "document:x", "admin", 400);
        String docId = upload("q3.txt", "Q3 revenue was $42M.");
        grant(docId, "{\"subject\":\"group:" + group + "\",\"permission\":\"VIEWER\"}", "admin", 400);
        grant(docId, "{\"subject\":\"user:bob\",\"permission\":\"VIEWER\"}", "bob", 403);
        grant(docId, "{\"userId\":\"nobody\",\"permission\":\"VIEWER\"}", "admin", 404);
    }
}
