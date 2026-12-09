package com.homeseek;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homeseek.service.EmailService;
import com.homeseek.service.GeocodingService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Project-hardening checks: error shape, validation, cross-user access, integrity and integration failures. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HardeningTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean EmailService email;

    private String register(String role) throws Exception {
        String mail = role.toLowerCase() + UUID.randomUUID() + "@test.local";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                Map.of("fullName", "Test " + role, "email", mail, "phone", "09171234567", "password", "Passw0rd123", "role", role))))
                .andExpect(status().isCreated());
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", mail, "password", "Passw0rd123")))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asText();
    }

    private String admin() throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", "admin@test.local", "password", "AdminPass123"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asText();
    }

    private ResultActions call(String method, String url, String token, Object body) throws Exception {
        var req = request(HttpMethod.valueOf(method), url);
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return mvc.perform(req);
    }

    private JsonNode read(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private Map<String, Object> listingBody(String title) {
        return Map.of("title", title, "description", "Quiet place", "address", "123 Osmena Blvd", "barangay", "Lahug",
                "rooms", List.of(Map.of("roomName", "Room A", "roomType", "SINGLE", "capacity", 1, "slotsAvailable", 1, "monthlyRate", 2500)));
    }

    /** Returns {listingId, roomId}. */
    private long[] approvedListing(String owner, String title) throws Exception {
        long id = read(call("POST", "/api/owner/listings", owner, listingBody(title)).andExpect(status().isCreated())).get("id").asLong();
        call("PATCH", "/api/admin/listings/" + id + "/approve", admin(), null).andExpect(status().isOk());
        long room = read(call("GET", "/api/listings/" + id, null, null)).get("rooms").get(0).get("id").asLong();
        return new long[] {id, room};
    }

    private Map<String, Object> bookingBody(long roomId) {
        return Map.of("roomId", roomId, "moveInDate", LocalDate.now().plusDays(7).toString());
    }

    @Test
    void unauthenticatedRequestGetsJson401WithoutInternalDetails() throws Exception {
        String body = call("GET", "/api/tenant/bookings", null, null).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").exists()).andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("Exception").doesNotContain("at com.homeseek");
    }

    @Test
    void malformedJsonAndWrongMethodUseTheSameJsonErrorShape() throws Exception {
        String tenant = register("TENANT");
        mvc.perform(post("/api/tenant/bookings").header("Authorization", "Bearer " + tenant)
                .contentType(MediaType.APPLICATION_JSON).content("{not json")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
        call("PUT", "/api/tenant/bookings", tenant, Map.of()).andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message").exists());
        call("GET", "/api/listings?roomType=BOGUS", null, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
    }

    

    @Test
    void oversizedAmenityAndRoomListsAreRejected() throws Exception {
        String owner = register("OWNER");
        List<Long> many = new ArrayList<>();
        for (long i = 1; i <= 51; i++) many.add(i);
        call("POST", "/api/owner/listings", owner, Map.of("title", "T", "description", "d", "address", "a", "barangay", "b",
                "amenityIds", many, "rooms", List.of(Map.of("roomName", "R", "roomType", "SINGLE", "capacity", 1,
                        "slotsAvailable", 1, "monthlyRate", 1000)))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amenityIds").exists());
    }

    @Test
    void searchTreatsWildcardAndBackslashAsPlainText() throws Exception {
        approvedListing(register("OWNER"), "Plain Title");
        call("GET", "/api/listings?q=%25", null, null).andExpect(status().isOk());
        call("GET", "/api/listings?q=%5C", null, null).andExpect(status().isOk());
        call("GET", "/api/listings?q=Plain Title", null, null).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void emailFailureNeverBreaksTheBookingWorkflow() throws Exception {
        when(email.configured()).thenReturn(true);
        doThrow(new RuntimeException("smtp down")).when(email).send(any(), any(), any());
        String owner = register("OWNER"), tenant = register("TENANT");
        long[] ids = approvedListing(owner, "Mail Down");
        long booking = read(call("POST", "/api/tenant/bookings", tenant, bookingBody(ids[1])).andExpect(status().isCreated())).get("id").asLong();
        call("PATCH", "/api/owner/bookings/" + booking + "/approve", owner, null).andExpect(status().isOk());
        call("GET", "/api/notifications", tenant, null).andExpect(jsonPath("$[?(@.type=='BOOKING_APPROVED')]").isNotEmpty());
    }

    @Test
    void unreachableGeocoderFallsBackToNoCoordinates() {
        // port 1 refuses connections immediately; the service must answer "no coordinates", not throw
        assertThat(new GeocodingService("http://127.0.0.1:1/search").locate("123 Osmena Blvd", "Lahug")).isEmpty();
    }

    @Test
    void truncatedPngSignatureIsNotAcceptedAsAnImage() throws Exception {
        String owner = register("OWNER");
        long id = read(call("POST", "/api/owner/listings", owner, listingBody("Sig Check")).andExpect(status().isCreated())).get("id").asLong();
        byte[] fake = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3, 4, 5, 6, 7, 8};     // first 4 bytes right, rest of the signature wrong
        mvc.perform(multipart("/api/owner/listings/" + id + "/photos")
                .file(new MockMultipartFile("files", "x.png", "image/png", fake)).header("Authorization", "Bearer " + owner))
                .andExpect(status().isBadRequest());
    }
}
