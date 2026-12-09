package ma.youcode.covoiturage;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CatalogApiIntegrationTest extends PostgresApiIntegrationTest {

    @Test
    void conducteurPassagerEtVehiculePeuventEtreConsultesModifiesEtSupprimes() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String conducteurEmail = "conducteur-" + suffix + "@example.ma";
        String password = "Password123";
        ResponseEntity<Map<String, Object>> conducteurResponse = request(
                HttpMethod.POST,
                "/api/auth/register/conducteur",
                Map.of(
                        "nom", "Initial",
                        "prenom", "Conducteur",
                        "email", conducteurEmail,
                        "telephone", "0600000003",
                        "numeroPermis", "PERMIS-" + suffix,
                        "motDePasse", password
                ),
                null,
                null
        );
        assertThat(conducteurResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long conducteurId = ((Number) conducteurResponse.getBody().get("id")).longValue();

        assertThat(getList("/api/conducteurs", conducteurEmail, password).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(request(
                HttpMethod.PUT,
                "/api/conducteurs/" + conducteurId,
                Map.of(
                        "id", conducteurId,
                        "nom", "Modifie",
                        "prenom", "Conducteur",
                        "email", conducteurEmail,
                        "telephone", "0600000004",
                        "numeroPermis", "PERMIS-" + suffix
                ),
                conducteurEmail,
                password
        ).getStatusCode()).isEqualTo(HttpStatus.OK);

        String passagerEmail = "passager-" + suffix + "@example.ma";
        ResponseEntity<Map<String, Object>> passagerResponse = request(
                HttpMethod.POST,
                "/api/auth/register/passager",
                Map.of(
                        "nom", "Initial",
                        "prenom", "Passager",
                        "email", passagerEmail,
                        "telephone", "0600000005",
                        "motDePasse", password
                ),
                null,
                null
        );
        assertThat(passagerResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long passagerId = ((Number) passagerResponse.getBody().get("id")).longValue();

        assertThat(getList("/api/passagers", conducteurEmail, password).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(request(
                HttpMethod.PUT,
                "/api/passagers/" + passagerId,
                Map.of(
                        "id", passagerId,
                        "nom", "Modifie",
                        "prenom", "Passager",
                        "email", passagerEmail,
                        "telephone", "0600000006"
                ),
                conducteurEmail,
                password
        ).getStatusCode()).isEqualTo(HttpStatus.OK);

        String immatriculation = "TEST-" + suffix;
        ResponseEntity<Map<String, Object>> vehiculeResponse = request(
                HttpMethod.POST,
                "/api/vehicules",
                Map.of(
                        "marque", "Renault",
                        "modele", "Clio",
                        "immatriculation", immatriculation,
                        "couleur", "Bleue",
                        "capacite", 4,
                        "conducteurId", conducteurId
                ),
                conducteurEmail,
                password
        );
        assertThat(vehiculeResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long vehiculeId = ((Number) vehiculeResponse.getBody().get("id")).longValue();

        assertThat(getList("/api/vehicules", conducteurEmail, password).getStatusCode())
                .isEqualTo(HttpStatus.OK);
        assertThat(request(
                HttpMethod.PUT,
                "/api/vehicules/" + vehiculeId,
                Map.of(
                        "id", vehiculeId,
                        "marque", "Peugeot",
                        "modele", "208",
                        "immatriculation", immatriculation,
                        "couleur", "Grise",
                        "capacite", 4,
                        "conducteurId", conducteurId
                ),
                conducteurEmail,
                password
        ).getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(request(
                HttpMethod.DELETE, "/api/vehicules/" + vehiculeId, null,
                conducteurEmail, password
        ).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(request(
                HttpMethod.DELETE, "/api/passagers/" + passagerId, null,
                conducteurEmail, password
        ).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(request(
                HttpMethod.DELETE, "/api/conducteurs/" + conducteurId, null,
                conducteurEmail, password
        ).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }
}
