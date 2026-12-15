package com.hrms;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Runs the whole application against a real PostgreSQL started by Testcontainers:
 * Liquibase migrations, the demo data seeder, JWT login and the role rules over real HTTP.
 */
@Testcontainers
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "jwt.secret=test-only-secret-key-with-more-than-32-characters",
                "app.seed-demo-data=true"
        })
class HrmsIntegrationTest {

    private static final String DEMO_PASSWORD = "Demo@12345";
    private static final Pattern TOKEN = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern TOTAL = Pattern.compile("\"totalElements\"\\s*:\\s*(\\d+)");

    private static final TimeZone ORIGINAL_ZONE = TimeZone.getDefault();

    static {
        // Postgres 17 rejects the legacy zone id "Asia/Calcutta" that some JVMs report as default
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
    }

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @AfterAll
    static void restoreTimeZone() {
        TimeZone.setDefault(ORIGINAL_ZONE);
    }

    @Value("${local.server.port}")
    private int port;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void migrationsAndDemoSeedRunOnRealPostgres() throws Exception {
        String token = loginAs("admin");

        HttpResponse<String> response = get("/api/employees?size=200", token);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(total(response.body())).isEqualTo(20);
    }

    @Test
    void requestWithoutTokenIsRejected() throws Exception {
        assertThat(get("/api/employees", null).statusCode()).isEqualTo(401);
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        HttpResponse<String> response = login("admin", "wrong-password");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).doesNotContain("token");
    }

    @Test
    void employeeCannotReadPayrollButAdminCan() throws Exception {
        assertThat(get("/api/payroll", loginAs("employee")).statusCode()).isEqualTo(403);
        assertThat(get("/api/payroll", loginAs("admin")).statusCode()).isEqualTo(200);
    }

    @Test
    void employeeCannotCreateEmployees() throws Exception {
        HttpResponse<String> response = post("/api/employees", "{}", loginAs("employee"));

        assertThat(response.statusCode()).isEqualTo(403);
    }

    @Test
    void employeeCannotSeePendingLeaveApprovals() throws Exception {
        assertThat(get("/api/leave-requests/pending", loginAs("employee")).statusCode()).isEqualTo(403);
        assertThat(get("/api/leave-requests/pending", loginAs("manager")).statusCode()).isEqualTo(200);
    }

    private String loginAs(String username) throws Exception {
        HttpResponse<String> response = login(username, DEMO_PASSWORD);
        assertThat(response.statusCode()).isEqualTo(200);
        Matcher matcher = TOKEN.matcher(response.body());
        assertThat(matcher.find()).as("login response has a token").isTrue();
        return matcher.group(1);
    }

    private int total(String body) {
        Matcher matcher = TOTAL.matcher(body);
        assertThat(matcher.find()).as("response has totalElements").isTrue();
        return Integer.parseInt(matcher.group(1));
    }

    private HttpResponse<String> login(String username, String password) throws Exception {
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
        return post("/api/auth/login", body, null);
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        return send(request(path, token).GET().build());
    }

    private HttpResponse<String> post(String path, String json, String token) throws Exception {
        return send(request(path, token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build());
    }

    private HttpRequest.Builder request(String path, String token) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return builder;
    }

    private HttpResponse<String> send(HttpRequest request) throws Exception {
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
