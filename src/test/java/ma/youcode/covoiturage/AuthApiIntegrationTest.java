package ma.youcode.covoiturage;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AuthApiIntegrationTest extends PostgresApiIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void inscriptionConducteurAuthentifieEtProtegeLesRoutes() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String email = "conducteur-" + suffix + "@example.ma";
        String password = "Password123";
        Map<String, Object> inscription = Map.of(
                "nom", "Integration",
                "prenom", "Conducteur",
                "email", email,
                "telephone", "0600000001",
                "numeroPermis", "PERMIS-" + suffix,
                "motDePasse", password
        );

        ResponseEntity<Map<String, Object>> response = request(
                HttpMethod.POST, "/api/auth/register/conducteur", inscription, null, null
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).doesNotContainKeys("motDePasse", "password");
        long conducteurId = ((Number) response.getBody().get("id")).longValue();
        verifierCompteEnBase(email, password, "CONDUCTEUR");

        assertThat(requestWithoutAuth(HttpMethod.GET, "/api/conducteurs").getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(request(
                HttpMethod.GET, "/api/conducteurs/" + conducteurId, null, email, password
        ).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(request(
                HttpMethod.GET, "/api/conducteurs/" + conducteurId, null, email, "incorrect"
        ).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(request(
                HttpMethod.GET, "/api/conducteurs", null, "unknown@example.ma", password
        ).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void inscriptionPassagerEstPubliqueEtNeRetournePasLeMotDePasse() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String email = "passager-" + suffix + "@example.ma";
        Map<String, Object> inscription = Map.of(
                "nom", "Integration",
                "prenom", "Passager",
                "email", email,
                "telephone", "0600000002",
                "motDePasse", "Password123"
        );

        ResponseEntity<Map<String, Object>> response = request(
                HttpMethod.POST, "/api/auth/register/passager", inscription, null, null
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).containsEntry("email", email);
        assertThat(response.getBody()).doesNotContainKeys("motDePasse", "password");
        verifierCompteEnBase(email, "Password123", "PASSAGER");
    }

    @Test
    void inscriptionAvecEmailDejaUtiliseRetourne409() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        Map<String, Object> inscription = Map.of(
                "nom", "Integration",
                "prenom", "Conducteur",
                "email", "duplicate-" + suffix + "@example.ma",
                "telephone", "0600000007",
                "numeroPermis", "PERMIS-" + suffix,
                "motDePasse", "Password123"
        );

        assertThat(request(
                HttpMethod.POST, "/api/auth/register/conducteur", inscription, null, null
        ).getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<Map<String, Object>> duplicate = request(
                HttpMethod.POST, "/api/auth/register/conducteur", inscription, null, null
        );

        assertThat(duplicate.getStatusCode())
                .as("Duplicate registration response body: %s", duplicate.getBody())
                .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void inscriptionAvecDonneesInvalidesRetourne400() throws Exception {
        ResponseEntity<String> response = requestWithoutAuth(
                HttpMethod.POST, "/api/auth/register/passager"
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void documentationSwaggerEstPublique() throws Exception {
        assertThat(requestWithoutAuth(HttpMethod.GET, "/v3/api-docs").getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(requestWithoutAuth(HttpMethod.GET, "/swagger-ui/index.html").getStatusCode())
                .isEqualTo(HttpStatus.OK);
    }

    private void verifierCompteEnBase(String email, String rawPassword, String role) {
        Map<String, Object> compte = jdbcTemplate.queryForMap(
                "select mot_de_passe, role from utilisateurs where email = ?",
                email
        );
        String passwordHash = compte.get("mot_de_passe").toString();

        assertThat(passwordHash).isNotEqualTo(rawPassword);
        assertThat(passwordEncoder.matches(rawPassword, passwordHash)).isTrue();
        assertThat(compte.get("role")).isEqualTo(role);
    }
}
