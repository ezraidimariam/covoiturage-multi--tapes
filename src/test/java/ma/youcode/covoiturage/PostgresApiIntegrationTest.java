package ma.youcode.covoiturage;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.docker.compose.enabled=false"
)
abstract class PostgresApiIntegrationTest {
    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16")
                    .withDatabaseName("covoiturage_tests")
                    .withUsername("test")
                    .withPassword("test");

    static {
        POSTGRES.start();
    }

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<Map<String, Object>>> LIST_TYPE = new TypeReference<>() {};
    private static final HttpClient HTTP_CLIENT = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @DynamicPropertySource
    static void configurePostgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    protected ResponseEntity<Map<String, Object>> request(
            HttpMethod method,
            String path,
            Object body,
            String username,
            String password) throws Exception {
        HttpResponse<String> response = send(method, path, body, username, password);
        Map<String, Object> responseBody = response.body().isBlank()
                ? null
                : objectMapper.readValue(response.body(), MAP_TYPE);
        return ResponseEntity.status(response.statusCode()).body(responseBody);
    }

    protected ResponseEntity<String> requestWithoutAuth(
            HttpMethod method,
            String path) throws Exception {
        HttpResponse<String> response = send(method, path, null, null, null);
        return ResponseEntity.status(response.statusCode()).body(response.body());
    }

    protected ResponseEntity<List<Map<String, Object>>> getList(
            String path,
            String username,
            String password) throws Exception {
        HttpResponse<String> response = send(HttpMethod.GET, path, null, username, password);
        List<Map<String, Object>> responseBody = objectMapper.readValue(response.body(), LIST_TYPE);
        return ResponseEntity.status(response.statusCode()).body(responseBody);
    }

    protected String url(String path) {
        return "http://localhost:" + port + path;
    }

    private HttpResponse<String> send(
            HttpMethod method,
            String path,
            Object body,
            String username,
            String password) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(url(path)))
                .header("Accept", "application/json");
        if (username != null) {
            String credentials = username + ":" + password;
            String encoded = Base64.getEncoder().encodeToString(
                    credentials.getBytes(StandardCharsets.UTF_8)
            );
            builder.header("Authorization", "Basic " + encoded);
        }
        HttpRequest.BodyPublisher bodyPublisher;
        if (body == null) {
            bodyPublisher = HttpRequest.BodyPublishers.noBody();
        } else {
            builder.header("Content-Type", "application/json");
            bodyPublisher = HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body));
        }
        HttpRequest request = builder.method(method.name(), bodyPublisher).build();
        return HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
