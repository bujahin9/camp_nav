package com.campus;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class CampusApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    // Test 1: Check if searching for "T2.04" returns the correct room
    @Test
    public void testSearchByRoomCode() throws Exception {
        mockMvc.perform(get("/api/search").param("q", "T2.04"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("T2.04"))
                .andExpect(jsonPath("$[0].building").value("T Block"));
    }

    // Test 2: Check if searching for "Cafe" returns the correct facility
    @Test
    public void testSearchByFacility() throws Exception {
        mockMvc.perform(get("/api/search").param("q", "Cafe"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("A1.02"));
    }

    // Test 3: Check if the accessible filter hides non-accessible rooms
    @Test
    public void testSearchAccessibleOnly() throws Exception {
        // Searches for "lab", but since accessible=true, the non-accessible labs should be hidden
        mockMvc.perform(get("/api/search")
                .param("q", "lab")
                .param("accessible", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    // Test 4: Check if searching for something that doesn't exist returns empty
    @Test
    public void testSearchNoResults() throws Exception {
        mockMvc.perform(get("/api/search").param("q", "SwimmingPool"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    private static final String NEW_ROOM_JSON =
            "{\"code\":\"Z9.99\",\"building\":\"Z Block\",\"floor\":9,"
            + "\"facilities\":\"Test room\",\"accessible\":true}";

    // Helper: log in as admin and return "Bearer <session key>"
    private String loginAsAdmin() throws Exception {
        String body = mockMvc.perform(post("/api/admin/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"ADMIN\",\"password\":\"12345678\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        String token = body.replaceAll(".*\"token\"\\s*:\\s*\"([^\"]+)\".*", "$1");
        return "Bearer " + token;
    }

    // Test 5: Login with the correct ID and password succeeds
    @Test
    public void testAdminLoginSuccess() throws Exception {
        String auth = loginAsAdmin();
        mockMvc.perform(get("/api/admin/verify").header("Authorization", auth))
                .andExpect(status().isOk());
    }

    // Test 6: Login with a wrong password is rejected
    @Test
    public void testAdminLoginWrongPassword() throws Exception {
        mockMvc.perform(post("/api/admin/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"ADMIN\",\"password\":\"wrongpass\"}"))
                .andExpect(status().isUnauthorized());
    }

    // Test 7: Login with a wrong ID is rejected
    @Test
    public void testAdminLoginWrongId() throws Exception {
        mockMvc.perform(post("/api/admin/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":\"student\",\"password\":\"12345678\"}"))
                .andExpect(status().isUnauthorized());
    }

    // Test 8: Adding a room without logging in must be rejected
    @Test
    public void testAddRoomWithoutLoginIsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/admin/add-room")
                .contentType(MediaType.APPLICATION_JSON)
                .content(NEW_ROOM_JSON))
                .andExpect(status().isUnauthorized());
    }

    // Test 9: Adding a room with a fake session key must be rejected
    @Test
    public void testAddRoomWithFakeSessionIsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/admin/add-room")
                .header("Authorization", "Bearer not-a-real-session")
                .contentType(MediaType.APPLICATION_JSON)
                .content(NEW_ROOM_JSON))
                .andExpect(status().isUnauthorized());
    }

    // Test 10: A logged-in admin can add a room and it becomes searchable
    @Test
    public void testAddRoomWhenLoggedIn() throws Exception {
        String auth = loginAsAdmin();
        mockMvc.perform(post("/api/admin/add-room")
                .header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON)
                .content(NEW_ROOM_JSON))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/search").param("q", "Z9.99"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].building").value("Z Block"));
    }

    // Test 11: Adding a room whose code already exists is rejected
    @Test
    public void testAddDuplicateRoomIsConflict() throws Exception {
        String auth = loginAsAdmin();
        mockMvc.perform(post("/api/admin/add-room")
                .header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"t2.04\",\"building\":\"T Block\",\"floor\":2,"
                        + "\"facilities\":\"Duplicate\",\"accessible\":true}"))
                .andExpect(status().isConflict());
    }

    // Test 12: Adding a room with missing fields is rejected
    @Test
    public void testAddRoomWithMissingFieldsIsBadRequest() throws Exception {
        String auth = loginAsAdmin();
        mockMvc.perform(post("/api/admin/add-room")
                .header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"code\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    // Test 13: After logging out, the old session key no longer works
    @Test
    public void testLogoutEndsSession() throws Exception {
        String auth = loginAsAdmin();
        mockMvc.perform(post("/api/admin/logout").header("Authorization", auth))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/verify").header("Authorization", auth))
                .andExpect(status().isUnauthorized());
    }
}
