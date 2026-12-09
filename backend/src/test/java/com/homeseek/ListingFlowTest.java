package com.homeseek;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homeseek.service.EmailService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Increment 3 workflow against the in-memory database: listing -> admin approval -> public search -> booking ->
 * approval (slot count) -> messages, notifications, favorites, and the role/ownership rules. Email is mocked.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ListingFlowTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean EmailService email;

    private String register(String role) throws Exception {
        String mail = role.toLowerCase() + UUID.randomUUID() + "@test.local";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                Map.of("fullName", "Test " + role, "email", mail, "phone", "09171234567", "password", "Passw0rd123", "role", role))))
                .andExpect(status().isCreated());
        return login(mail, "Passw0rd123");
    }

    private String login(String mail, String pw) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", mail, "password", pw)))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asText();
    }

    private ResultActions call(String method, String url, String token, Object body) throws Exception {
        var req = request(org.springframework.http.HttpMethod.valueOf(method), url);
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return mvc.perform(req);
    }

    private JsonNode read(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private Map<String, Object> listingBody(String title, int slots, double rate) {
        return Map.of("title", title, "description", "Quiet place near the university", "address", "123 Osmena Blvd",
                "barangay", "Lahug", "amenityIds", List.of(1),
                "rooms", List.of(Map.of("roomName", "Room A", "roomType", "SINGLE", "capacity", slots,
                        "slotsAvailable", slots, "monthlyRate", rate)));
    }

    private String adminToken() throws Exception {
        return login("admin@test.local", "AdminPass123");
    }

    private long createApproved(String owner, String title, int slots, double rate) throws Exception {
        long id = read(call("POST", "/api/owner/listings", owner, listingBody(title, slots, rate)).andExpect(status().isCreated())).get("id").asLong();
        call("PATCH", "/api/admin/listings/" + id + "/approve", adminToken(), null).andExpect(status().isOk());
        return id;
    }

    @Test
    void pendingListingIsHiddenUntilAdminApprovesThenSearchable() throws Exception {
        String owner = register("OWNER");
        JsonNode created = read(call("POST", "/api/owner/listings", owner, listingBody("Hidden Haven", 2, 3000)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING")).andExpect(jsonPath("$.lowestRate").value(3000)));
        long id = created.get("id").asLong();
        call("GET", "/api/listings/" + id, null, null).andExpect(status().isNotFound());
        call("GET", "/api/listings?q=Hidden Haven", null, null).andExpect(jsonPath("$.totalElements").value(0));

        call("PATCH", "/api/admin/listings/" + id + "/approve", adminToken(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        call("GET", "/api/listings/" + id, null, null).andExpect(status().isOk()).andExpect(jsonPath("$.available").value(true));
        call("GET", "/api/listings?q=hidden haven&barangay=lahug&minPrice=2500&maxPrice=3500&roomType=SINGLE&amenities=1", null, null)
                .andExpect(jsonPath("$.totalElements").value(1));
        call("GET", "/api/listings?q=Hidden Haven&maxPrice=2000", null, null).andExpect(jsonPath("$.totalElements").value(0));
        call("GET", "/api/listings?minPrice=5000&maxPrice=1000", null, null).andExpect(status().isBadRequest());
    }

    @Test
    void rejectNeedsReasonAndEditSendsListingBackForReview() throws Exception {
        String owner = register("OWNER");
        String admin = adminToken();
        long id = read(call("POST", "/api/owner/listings", owner, listingBody("Needs Work", 1, 2000)).andExpect(status().isCreated())).get("id").asLong();
        call("PATCH", "/api/admin/listings/" + id + "/reject", admin, Map.of("reason", "too short")).andExpect(status().isBadRequest());   // FR-046: at least 10 characters
        call("PATCH", "/api/admin/listings/" + id + "/reject", admin, Map.of("reason", "Photos missing")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
        call("GET", "/api/listings/" + id, null, null).andExpect(status().isNotFound());      // NFR-030: REJECTED is never public
        call("PATCH", "/api/admin/listings/" + id + "/approve", admin, null).andExpect(status().isConflict());
        call("PUT", "/api/owner/listings/" + id, owner, listingBody("Needs Work v2", 1, 2000)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING")).andExpect(jsonPath("$.rejectionReason").doesNotExist());
    }

    @Test
    void rolesAndOwnershipAreEnforcedOnServer() throws Exception {
        String owner = register("OWNER"), other = register("OWNER"), tenant = register("TENANT");
        long id = createApproved(owner, "Mine Only", 1, 2500);
        call("POST", "/api/owner/listings", tenant, listingBody("x", 1, 1000)).andExpect(status().isForbidden());
        call("POST", "/api/owner/listings", null, listingBody("x", 1, 1000)).andExpect(status().isUnauthorized());
        call("PATCH", "/api/admin/listings/" + id + "/approve", owner, null).andExpect(status().isForbidden());
        call("PUT", "/api/owner/listings/" + id, other, listingBody("Hijack", 1, 1000)).andExpect(status().isNotFound());
        call("DELETE", "/api/owner/listings/" + id, other, null).andExpect(status().isNotFound());
        call("POST", "/api/tenant/bookings", owner, Map.of("roomId", 1, "moveInDate", LocalDate.now().plusDays(5).toString()))
                .andExpect(status().isForbidden());
        call("GET", "/api/admin/users", tenant, null).andExpect(status().isForbidden());
    }

    @Test
    void listingValidationRejectsBadInput() throws Exception {
        String owner = register("OWNER");
        call("POST", "/api/owner/listings", owner, Map.of("title", "", "description", "d", "address", "a", "barangay", "b"))
                .andExpect(status().isBadRequest());
        call("POST", "/api/owner/listings", owner, listingBody("No rooms", 1, 1000).entrySet().stream()
                .filter(e -> !e.getKey().equals("rooms")).collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)))
                .andExpect(status().isBadRequest());
        call("POST", "/api/owner/listings", owner, listingBody("Free", 1, 0)).andExpect(status().isBadRequest());
    }

    @Test
    void approvingTheLastSlotMarksRoomFullAndSecondApprovalIsRefused() throws Exception {
        String owner = register("OWNER"), t1 = register("TENANT"), t2 = register("TENANT");
        long listingId = createApproved(owner, "One Slot", 1, 2800);
        long roomId = read(call("GET", "/api/listings/" + listingId, null, null)).get("rooms").get(0).get("id").asLong();
        Map<String, Object> req = Map.of("roomId", roomId, "moveInDate", LocalDate.now().plusDays(10).toString(), "message", "Hi");

        call("POST", "/api/tenant/bookings", t1, Map.of("roomId", roomId, "moveInDate", LocalDate.now().minusDays(1).toString()))
                .andExpect(status().isBadRequest());
        long b1 = read(call("POST", "/api/tenant/bookings", t1, req).andExpect(status().isCreated())).get("id").asLong();
        call("POST", "/api/tenant/bookings", t1, req).andExpect(status().isConflict());          // duplicate pending
        long b2 = read(call("POST", "/api/tenant/bookings", t2, req).andExpect(status().isCreated())).get("id").asLong();

        call("GET", "/api/owner/bookings", owner, null).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].tenantEmail").exists());
        call("GET", "/api/tenant/bookings", t1, null).andExpect(jsonPath("$[0].tenantEmail").doesNotExist());

        call("PATCH", "/api/owner/bookings/" + b1 + "/approve", t1, null).andExpect(status().isForbidden());
        call("PATCH", "/api/owner/bookings/" + b1 + "/approve", owner, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        call("GET", "/api/listings/" + listingId, null, null).andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.rooms[0].availabilityStatus").value("RESERVED"))   // FR-040
                .andExpect(jsonPath("$.rooms[0].slotsAvailable").value(0));
        call("PATCH", "/api/owner/bookings/" + b2 + "/approve", owner, null).andExpect(status().isConflict());
        call("PATCH", "/api/owner/bookings/" + b1 + "/approve", owner, null).andExpect(status().isConflict());   // double click
        call("POST", "/api/tenant/bookings", register("TENANT"), req).andExpect(status().isConflict());          // room is full
        call("PATCH", "/api/owner/bookings/" + b2 + "/decline", owner, null).andExpect(status().isOk());

        // FR-031: a tenant who saved the full listing is told when a slot opens again
        call("PUT", "/api/tenant/favorites/" + listingId, t2, null).andExpect(status().isNoContent());
        call("PATCH", "/api/owner/listings/" + listingId + "/rooms/" + roomId, owner, Map.of("availabilityStatus", "AVAILABLE", "slotsAvailable", 1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.available").value(true));
        call("GET", "/api/notifications", t2, null).andExpect(jsonPath("$[?(@.type=='AVAILABILITY')]").isNotEmpty());
        call("PATCH", "/api/tenant/bookings/" + b2 + "/cancel", t2, null).andExpect(status().isConflict());
    }

    @Test
    void tenantCanCancelPendingRequestAndOtherTenantCannot() throws Exception {
        String owner = register("OWNER"), t1 = register("TENANT"), t2 = register("TENANT");
        long listingId = createApproved(owner, "Cancel Me", 2, 2000);
        long roomId = read(call("GET", "/api/listings/" + listingId, null, null)).get("rooms").get(0).get("id").asLong();
        long b = read(call("POST", "/api/tenant/bookings", t1, Map.of("roomId", roomId, "moveInDate", LocalDate.now().toString()))
                .andExpect(status().isCreated())).get("id").asLong();
        call("PATCH", "/api/tenant/bookings/" + b + "/cancel", t2, null).andExpect(status().isNotFound());
        call("PATCH", "/api/tenant/bookings/" + b + "/cancel", t1, null).andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void messagingRulesNotificationsAndFavorites() throws Exception {
        String owner = register("OWNER"), tenant = register("TENANT"), stranger = register("TENANT");
        long id = createApproved(owner, "Chat House", 1, 2200);
        long ownerId = read(call("GET", "/api/listings/" + id, null, null)).get("ownerId").asLong();

        call("POST", "/api/messages", tenant, Map.of("listingId", id, "content", "Is it available?")).andExpect(status().isCreated());
        call("POST", "/api/messages", tenant, Map.of("listingId", id, "content", " ")).andExpect(status().isBadRequest());
        long tenantId = read(call("GET", "/api/messages", owner, null)).get(0).get("otherId").asLong();
        call("GET", "/api/messages", owner, null).andExpect(jsonPath("$[0].unread").value(1));
        call("POST", "/api/messages", owner, Map.of("listingId", id, "receiverId", tenantId, "content", "Yes")).andExpect(status().isCreated());
        long strangerId = read(call("GET", "/api/profile", stranger, null)).get("id").asLong();
        call("POST", "/api/messages", owner, Map.of("listingId", id, "receiverId", strangerId, "content", "Hi")).andExpect(status().isForbidden());
        call("POST", "/api/messages", adminToken(), Map.of("listingId", id, "content", "Hi")).andExpect(status().isForbidden());

        call("GET", "/api/messages/" + id + "/" + tenantId, owner, null).andExpect(jsonPath("$.length()").value(2));
        call("GET", "/api/messages", owner, null).andExpect(jsonPath("$[0].unread").value(0));
        call("GET", "/api/messages/" + id + "/" + ownerId, tenant, null).andExpect(jsonPath("$.length()").value(2));

        call("GET", "/api/notifications/unread-count", owner, null).andExpect(status().isOk());
        JsonNode n = read(call("GET", "/api/notifications", owner, null).andExpect(jsonPath("$[0].type").exists()));
        assertThat(n.size()).isGreaterThanOrEqualTo(2);                 // listing approved + new message
        call("PATCH", "/api/notifications/read-all", owner, null).andExpect(status().isNoContent());
        call("GET", "/api/notifications/unread-count", owner, null).andExpect(jsonPath("$.notifications").value(0));
        verify(email, never()).send(any(), any(), any());               // mail is not configured in tests, so nothing is sent

        call("PUT", "/api/tenant/favorites/" + id, tenant, null)
        .andExpect(status().isNoContent());

        call("PUT", "/api/tenant/favorites/" + id, tenant, null)
                .andExpect(status().isNoContent()); // idempotent

        call("GET", "/api/tenant/favorites", tenant, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        call("GET", "/api/tenant/favorites", stranger, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        call("DELETE", "/api/tenant/favorites/" + id, tenant, null)
                .andExpect(status().isNoContent());

        call("GET", "/api/tenant/favorites", tenant, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        }

    @Test
    void photoUploadAcceptsRealImagesOnlyAndServesThemPublicly() throws Exception {
        String owner = register("OWNER");
        long id = read(call("POST", "/api/owner/listings", owner, listingBody("Photo Pad", 1, 2000)).andExpect(status().isCreated())).get("id").asLong();
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        mvc.perform(multipart("/api/owner/listings/" + id + "/photos")
                .file(new MockMultipartFile("files", "fake.png", "image/png", "not an image at all".getBytes()))
                .header("Authorization", "Bearer " + owner)).andExpect(status().isBadRequest());
        String url = read(mvc.perform(multipart("/api/owner/listings/" + id + "/photos")
                .file(new MockMultipartFile("files", "room.png", "image/png", png)).header("Authorization", "Bearer " + owner))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.photos[0].cover").value(true))).get("coverUrl").asText();
        mvc.perform(get(url)).andExpect(status().isOk());
    }

    @Test
    void adminCannotDeactivateUserWhenActiveFieldIsMissing() throws Exception {
        String admin = adminToken();
        String owner = register("OWNER");

        long ownerId = read(call("GET", "/api/profile", owner, null))
                .get("id").asLong();

        call("PATCH", "/api/admin/users/" + ownerId + "/active",
                admin, Map.of())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists())
                .andExpect(jsonPath("$.errors.active").value("active is required"));

        call("GET", "/api/profile", owner, null)
                .andExpect(status().isOk());
    }

    @Test
    void adminCanDeactivateUserWhoThenCannotLogIn() throws Exception {
        String admin = adminToken();
        String mail = "victim" + UUID.randomUUID() + "@test.local";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                Map.of("fullName", "Victim User", "email", mail, "phone", "09171234567", "password", "Passw0rd123", "role", "TENANT"))));
        long uid = read(call("GET", "/api/admin/users?q=" + mail, admin, null).andExpect(jsonPath("$.length()").value(1))).get(0).get("id").asLong();
        call("PATCH", "/api/admin/users/" + uid + "/active", admin, Map.of("active", false)).andExpect(jsonPath("$.active").value(false));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("email", mail, "password", "Passw0rd123")))).andExpect(status().is4xxClientError());
    }

    @Test
    void archivedListingAndListingOfDeactivatedOwnerAreNotPublic() throws Exception {
        String admin = adminToken();
        String owner = register("OWNER"), other = register("OWNER"), tenant = register("TENANT");
        long archived = createApproved(owner, "Gone Soon", 1, 2100);
        call("DELETE", "/api/owner/listings/" + archived, owner, null).andExpect(status().isNoContent());
        call("GET", "/api/listings/" + archived, null, null).andExpect(status().isNotFound());           // NFR-030: ARCHIVED

        long id = createApproved(other, "Owner Will Go", 1, 2100);
        long ownerId = read(call("GET", "/api/profile", other, null)).get("id").asLong();
        call("PATCH", "/api/admin/users/" + ownerId + "/active", admin, Map.of("active", false)).andExpect(status().isOk());
        call("GET", "/api/listings/" + id, null, null).andExpect(status().isNotFound());                // FR-021, FR-048
        call("GET", "/api/listings?q=Owner Will Go", null, null).andExpect(jsonPath("$.totalElements").value(0));
        call("POST", "/api/messages", tenant, Map.of("listingId", id, "content", "hello")).andExpect(status().isBadRequest());
    }
}
