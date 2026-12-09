package com.armand.maintenancetracker;

import com.armand.maintenancetracker.entity.AppUser;
import com.armand.maintenancetracker.enums.Role;
import com.armand.maintenancetracker.repository.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the AI copilot endpoints stay safe and honest when the local model is
 * disabled: no Ollama call is attempted, role gating still applies, and callers get a
 * clear 503 instead of a failed request.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        userRepository.save(user("admin", "admin-pass-123", Role.ADMIN));
        userRepository.save(user("tech", "tech-pass-123", Role.TECHNICIAN));
    }

    @Test
    void statusReportsDisabledWithoutCallingTheModel() throws Exception {
        String token = login("tech", "tech-pass-123");

        mockMvc.perform(get("/api/ai/status").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    void askAndDraftReturnServiceUnavailableWhenDisabled() throws Exception {
        String token = login("tech", "tech-pass-123");

        mockMvc.perform(post("/api/ai/ask")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I check the pump for cavitation?"}
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("disabled")));

        mockMvc.perform(post("/api/ai/draft-work-order")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"request":"Draft a pump inspection"}
                                """))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void askRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/ai/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"How do I check the pump for cavitation?"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void techniciansCannotUploadManualsOrReadAudit() throws Exception {
        String token = login("tech", "tech-pass-123");
        MockMultipartFile file = new MockMultipartFile(
                "file", "note.md", "text/markdown", "# Note\n\nCheck the guard.".getBytes());

        mockMvc.perform(multipart("/api/ai/manuals")
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/ai/audit").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminsCanReadManualsAndAuditButUploadStaysUnavailableWhileDisabled() throws Exception {
        String token = login("admin", "admin-pass-123");
        MockMultipartFile file = new MockMultipartFile(
                "file", "note.md", "text/markdown", "# Note\n\nCheck the guard.".getBytes());

        mockMvc.perform(get("/api/ai/manuals").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(get("/api/ai/audit").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        mockMvc.perform(multipart("/api/ai/manuals")
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isServiceUnavailable());
    }

    private AppUser user(String username, String rawPassword, Role role) {
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setEnabled(true);
        return user;
    }

    private String login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("token").asText();
    }
}
