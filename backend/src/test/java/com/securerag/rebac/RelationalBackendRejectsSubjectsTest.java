package com.securerag.rebac;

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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Default backend: user subjects keep working, group/project features answer 400. */
@AutoConfigureMockMvc
class RelationalBackendRejectsSubjectsTest extends IntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;

    @BeforeEach
    void seed() {
        users.save(new User("admin", "Admin", "admin@example.com", "ADMIN", "tenant_1"));
        users.save(new User("alice", "Alice", "alice@example.com", "USER", "tenant_1"));
    }

    @Test
    void groupSubjectsAndMembershipAreRejected() throws Exception {
        MvcResult upload = mvc.perform(multipart("/api/documents")
                        .file(new MockMultipartFile("file", "q3.txt", "text/plain", "Q3".getBytes()))
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk()).andReturn();
        String docId = com.jayway.jsonpath.JsonPath.read(upload.getResponse().getContentAsString(), "$.id");

        mvc.perform(post("/api/documents/" + docId + "/permissions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"group:finance#member\",\"permission\":\"VIEWER\"}")
                        .header("X-User-Id", "admin"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/groups/finance/members")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"user:alice\"}")
                        .header("X-User-Id", "admin"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/documents/" + docId + "/permissions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"user:alice\",\"permission\":\"VIEWER\"}")
                        .header("X-User-Id", "admin"))
                .andExpect(status().isOk());
    }
}
