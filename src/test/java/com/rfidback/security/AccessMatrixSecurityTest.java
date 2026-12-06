package com.rfidback.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.rfidback.entity.ReaderEntity;
import com.rfidback.repository.ReaderRepository;

/** Checks every existing route of the access matrix in spec 008 for each profile (SC-001). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccessMatrixSecurityTest {

    enum Profile { ANONYMOUS, OPERATEUR, CHEF_EQUIPE, ADMINISTRATEUR }

    record Route(HttpMethod method, String path, String body, Set<Profile> allowed) {
        @Override
        public String toString() {
            return method + " " + path;
        }
    }

    private static final String ID = "00000000-0000-0000-0000-000000000001";
    // Administrateur only: the Chef d'équipe is refused too (spec 019, FR-005).
    private static final Set<Profile> ADMIN_ONLY = EnumSet.of(Profile.ADMINISTRATEUR);
    private static final Set<Profile> LOGGED_IN =
            EnumSet.of(Profile.OPERATEUR, Profile.CHEF_EQUIPE, Profile.ADMINISTRATEUR);
    // The five pages the Chef d'équipe manages like the Administrateur (spec 019, FR-004).
    private static final Set<Profile> ADMIN_AND_CHEF = EnumSet.of(Profile.CHEF_EQUIPE, Profile.ADMINISTRATEUR);
    private static final Set<Profile> EVERYONE = EnumSet.allOf(Profile.class);

    private static final String PICKER_BODY = "{\"lastname\":\"Matrix\",\"firstname\":\"Test\"}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ReaderRepository readerRepository;

    private String readerToken;

    @BeforeEach
    void saveReader() {
        readerToken = readerRepository.save(ReaderEntity.builder().name("Matrix kiosk " + UUID.randomUUID()).build())
                .getApitoken();
    }

    static List<Route> routes() {
        return List.of(
                new Route(HttpMethod.GET, "/api/pickers", null, LOGGED_IN),
                new Route(HttpMethod.GET, "/api/pickers/" + ID, null, LOGGED_IN),
                new Route(HttpMethod.POST, "/api/pickers", PICKER_BODY, ADMIN_AND_CHEF),
                new Route(HttpMethod.PUT, "/api/pickers/" + ID, PICKER_BODY, ADMIN_AND_CHEF),
                new Route(HttpMethod.DELETE, "/api/pickers/" + ID, null, ADMIN_AND_CHEF),
                new Route(HttpMethod.GET, "/api/work-hours?day=2020-01-01", null, ADMIN_AND_CHEF),
                new Route(HttpMethod.PUT, "/api/work-hours",
                        "{\"day\":\"2020-01-01\",\"entries\":[{\"pickerId\":\"" + ID + "\",\"hours\":8}]}",
                        ADMIN_AND_CHEF),
                new Route(HttpMethod.GET, "/api/scan-settings", null, ADMIN_ONLY),
                new Route(HttpMethod.PUT, "/api/scan-settings", "{\"rereadWindowMinutes\":30,\"cheatWindowSeconds\":2}",
                        ADMIN_ONLY),
                new Route(HttpMethod.GET, "/api/readers", null, LOGGED_IN),
                new Route(HttpMethod.POST, "/api/readers",
                        "{\"uid\":\"Matrix reader " + UUID.randomUUID() + "\"}", ADMIN_ONLY),
                new Route(HttpMethod.PATCH, "/api/readers/" + ID, "{\"active\":true}", ADMIN_ONLY),
                new Route(HttpMethod.POST, "/api/readers/" + ID + "/token", null, ADMIN_ONLY),
                new Route(HttpMethod.DELETE, "/api/readers/" + ID, null, ADMIN_ONLY),
                new Route(HttpMethod.PUT, "/api/readers/" + ID + "/activities", "{\"activityIds\":[]}",
                        ADMIN_AND_CHEF),
                new Route(HttpMethod.GET, "/api/activities", null, LOGGED_IN),
                new Route(HttpMethod.POST, "/api/activities",
                        "{\"name\":\"Matrix activity " + UUID.randomUUID() + "\"}", ADMIN_AND_CHEF),
                new Route(HttpMethod.PATCH, "/api/activities/" + ID, "{\"active\":true}", ADMIN_AND_CHEF),
                new Route(HttpMethod.DELETE, "/api/activities/" + ID, null, ADMIN_AND_CHEF),
                new Route(HttpMethod.GET, "/api/lines/unknown-reader/current-activity", null, LOGGED_IN),
                new Route(HttpMethod.PUT, "/api/lines/unknown-reader/current-activity", "{\"activityId\":null}",
                        LOGGED_IN),
                new Route(HttpMethod.POST, "/api/tags/buckets/9999", "{\"uids\":[\"MATRIX-TAG\"]}", ADMIN_AND_CHEF),
                new Route(HttpMethod.POST, "/api/tags/registration-sessions", "{\"readerId\":\"" + ID + "\"}",
                        ADMIN_AND_CHEF),
                new Route(HttpMethod.GET, "/api/tags/registration-sessions/" + ID, null, ADMIN_AND_CHEF),
                new Route(HttpMethod.DELETE, "/api/tags/registration-sessions/" + ID, null, ADMIN_AND_CHEF),
                new Route(HttpMethod.POST, "/api/tags/registration-sessions/" + ID + "/save",
                        "{\"bucketNumber\":1}", ADMIN_AND_CHEF),
                new Route(HttpMethod.GET, "/api/buckets", null, ADMIN_AND_CHEF),
                new Route(HttpMethod.GET, "/api/buckets/" + ID, null, ADMIN_AND_CHEF),
                new Route(HttpMethod.PUT, "/api/buckets/" + ID + "/picker", "{\"pickerId\":\"" + ID + "\"}",
                        ADMIN_AND_CHEF),
                new Route(HttpMethod.DELETE, "/api/buckets/" + ID + "/picker", null, ADMIN_AND_CHEF),
                new Route(HttpMethod.DELETE, "/api/buckets/" + ID, null, ADMIN_AND_CHEF),
                new Route(HttpMethod.GET, "/api/records/stats", null, LOGGED_IN),
                new Route(HttpMethod.GET, "/api/records/readers/unknown-reader", null, LOGGED_IN),
                new Route(HttpMethod.PATCH, "/api/records/" + ID + "/conformity", "{\"isCompliant\":true}",
                        LOGGED_IN),
                new Route(HttpMethod.GET, "/api/records/" + ID + "/conformity-history", null, ADMIN_ONLY),
                new Route(HttpMethod.GET, "/api/records/anomalies", null, ADMIN_ONLY),
                new Route(HttpMethod.GET, "/api/users", null, ADMIN_ONLY),
                new Route(HttpMethod.POST, "/api/users",
                        "{\"username\":\"matrix-user\",\"password\":\"matrix-password\",\"role\":\"OPERATEUR\"}",
                        ADMIN_ONLY),
                new Route(HttpMethod.PATCH, "/api/users/" + ID, "{\"enabled\":true}", ADMIN_ONLY),
                new Route(HttpMethod.PUT, "/api/users/" + ID + "/password", "{\"password\":\"another-password\"}",
                        ADMIN_ONLY),
                new Route(HttpMethod.GET, "/api/auth/me", null, LOGGED_IN),
                new Route(HttpMethod.POST, "/api/auth/logout", null, LOGGED_IN),
                new Route(HttpMethod.GET, "/actuator/health", null, EVERYONE));
    }

    static Stream<Arguments> matrix() {
        return routes().stream()
                .flatMap(route -> Stream.of(Profile.values()).map(profile -> Arguments.of(route, profile)));
    }

    @ParameterizedTest(name = "{1} → {0}")
    @MethodSource("matrix")
    void accessMatchesSpecMatrix(Route route, Profile profile) throws Exception {
        MockHttpServletRequestBuilder builder = request(route.method(), route.path()).with(csrf());
        if (route.body() != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(route.body());
        }
        if (profile != Profile.ANONYMOUS) {
            builder.with(user(profile.name().toLowerCase(Locale.ROOT)).roles(profile.name()));
        }

        int status = mockMvc.perform(builder).andReturn().getResponse().getStatus();

        if (route.allowed().contains(profile)) {
            // Allowed: only the authorization outcome matters, the controller may answer 404/400 for fake ids.
            assertThat(status).isNotIn(401, 403);
        } else if (profile == Profile.ANONYMOUS) {
            assertThat(status).isEqualTo(401);
        } else {
            assertThat(status).isEqualTo(403);
        }
    }

    // The kiosk routes are checked with real data in KioskReaderTokenSecurityTest; health is outside /api/**.
    static Stream<Route> routesClosedToReaderTokens() {
        return routes().stream().filter(route -> !route.path().startsWith("/api/records/readers/")
                && !route.path().endsWith("/conformity")
                && !route.path().startsWith("/api/lines/")
                && !route.path().equals("/actuator/health"));
    }

    // A request carrying x-api-token is a reader request (spec 008, FR-005a): no session, no CSRF, 403 elsewhere.
    @ParameterizedTest(name = "reader token → {0}")
    @MethodSource("routesClosedToReaderTokens")
    void readerToken_onOtherRoutes_returns403(Route route) throws Exception {
        MockHttpServletRequestBuilder builder = request(route.method(), route.path()).header("x-api-token", readerToken);
        if (route.body() != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(route.body());
        }

        mockMvc.perform(builder).andExpect(status().isForbidden());
    }

    @Test
    void readerToken_unknown_returns401() throws Exception {
        mockMvc.perform(request(HttpMethod.GET, "/api/pickers").header("x-api-token", "unknown-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousWrite_withoutCsrfToken_returns403() throws Exception {
        mockMvc.perform(post("/api/pickers").contentType(MediaType.APPLICATION_JSON).content(PICKER_BODY))
                .andExpect(status().isForbidden());
    }
}
