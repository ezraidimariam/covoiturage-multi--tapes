package ma.youcode.covoiturage;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JourneyReservationApiIntegrationTest extends PostgresApiIntegrationTest {

    @Test
    void trajetMultiEtapesRechercheEtReservationSuiventLeCycleDeVie() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String driverEmail = "conducteur-" + suffix + "@example.ma";
        String passengerEmail = "passager-" + suffix + "@example.ma";
        String password = "Password123";

        long conducteurId = createConducteur(driverEmail, password, suffix);
        long passagerId = createPassager(passengerEmail, password, suffix);
        long vehiculeId = createVehicule(driverEmail, password, conducteurId, suffix);

        LocalDateTime departure = LocalDate.now().plusDays(5).atTime(9, 0);
        String villeDepart = "Depart" + suffix;
        String villeArrivee = "Arrivee" + suffix;
        ResponseEntity<Map<String, Object>> trajetResponse = request(
                HttpMethod.POST,
                "/api/trajets",
                Map.of(
                        "villeDepart", villeDepart,
                        "villeArrivee", villeArrivee,
                        "dateDepart", departure.toString(),
                        "placesProposees", 3,
                        "statut", "BROUILLON",
                        "conducteurId", conducteurId,
                        "vehiculeId", vehiculeId
                ),
                driverEmail,
                password
        );
        assertThat(trajetResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long trajetId = ((Number) trajetResponse.getBody().get("id")).longValue();
        assertThat(trajetResponse.getBody()).containsEntry("statut", "BROUILLON");

        ResponseEntity<Map<String, Object>> firstPoint = request(
                HttpMethod.POST,
                "/api/points-arret",
                Map.of(
                        "ville", villeDepart,
                        "ordre", 0,
                        "heurePassage", departure.toString(),
                        "prixDepuisDepart", 0,
                        "trajetId", trajetId
                ),
                driverEmail,
                password
        );
        assertThat(firstPoint.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long firstPointId = ((Number) firstPoint.getBody().get("id")).longValue();

        ResponseEntity<Map<String, Object>> lastPoint = request(
                HttpMethod.POST,
                "/api/points-arret",
                Map.of(
                        "ville", villeArrivee,
                        "ordre", 1,
                        "heurePassage", departure.plusHours(2).toString(),
                        "prixDepuisDepart", 100,
                        "trajetId", trajetId
                ),
                driverEmail,
                password
        );
        assertThat(lastPoint.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long lastPointId = ((Number) lastPoint.getBody().get("id")).longValue();

        assertThat(request(
                HttpMethod.POST, "/api/trajets/" + trajetId + "/publier",
                null, driverEmail, password
        ).getStatusCode()).isEqualTo(HttpStatus.OK);

        String searchPath = "/api/trajets/rechercher?villeDepart=" + villeDepart
                + "&villeArrivee=" + villeArrivee
                + "&dateDepart=" + departure.toLocalDate()
                + "&nombrePlaces=1&page=0&size=10";
        ResponseEntity<Map<String, Object>> search = request(
                HttpMethod.GET, searchPath, null, driverEmail, password
        );
        assertThat(search.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(search.getBody().get("content").toString()).contains(villeDepart);

        ResponseEntity<Map<String, Object>> reservation = request(
                HttpMethod.POST,
                "/api/reservations",
                Map.of(
                        "nombrePlaces", 1,
                        "passagerId", passagerId,
                        "trajetId", trajetId,
                        "pointMonteeId", firstPointId,
                        "pointDescenteId", lastPointId
                ),
                passengerEmail,
                password
        );
        assertThat(reservation.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long reservationId = ((Number) reservation.getBody().get("id")).longValue();
        assertThat(new BigDecimal(reservation.getBody().get("montantTotal").toString()))
                .isEqualByComparingTo("100.00");

        assertThat(request(
                HttpMethod.DELETE, "/api/points-arret/" + firstPointId, null,
                driverEmail, password
        ).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(request(
                HttpMethod.DELETE, "/api/passagers/" + passagerId, null,
                driverEmail, password
        ).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        assertThat(request(
                HttpMethod.PATCH, "/api/reservations/" + reservationId + "/annuler",
                null, passengerEmail, password
        ).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(request(
                HttpMethod.DELETE, "/api/reservations/" + reservationId, null,
                passengerEmail, password
        ).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(request(
                HttpMethod.DELETE, "/api/points-arret/" + firstPointId, null,
                driverEmail, password
        ).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        assertThat(request(
                HttpMethod.POST, "/api/trajets/" + trajetId + "/annuler",
                null, driverEmail, password
        ).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(request(
                HttpMethod.DELETE, "/api/trajets/" + trajetId, null,
                driverEmail, password
        ).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    private long createConducteur(String email, String password, String suffix) throws Exception {
        ResponseEntity<Map<String, Object>> response = request(
                HttpMethod.POST,
                "/api/auth/register/conducteur",
                Map.of(
                        "nom", "Integration",
                        "prenom", "Conducteur",
                        "email", email,
                        "telephone", "0600000011",
                        "numeroPermis", "PERMIS-" + suffix,
                        "motDePasse", password
                ),
                null,
                null
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return ((Number) response.getBody().get("id")).longValue();
    }

    private long createPassager(String email, String password, String suffix) throws Exception {
        ResponseEntity<Map<String, Object>> response = request(
                HttpMethod.POST,
                "/api/auth/register/passager",
                Map.of(
                        "nom", "Integration",
                        "prenom", "Passager",
                        "email", email,
                        "telephone", "0600000012",
                        "motDePasse", password
                ),
                null,
                null
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return ((Number) response.getBody().get("id")).longValue();
    }

    private long createVehicule(String email, String password, long conducteurId, String suffix) throws Exception {
        ResponseEntity<Map<String, Object>> response = request(
                HttpMethod.POST,
                "/api/vehicules",
                Map.of(
                        "marque", "Renault",
                        "modele", "Clio",
                        "immatriculation", "IMM-" + suffix,
                        "couleur", "Bleue",
                        "capacite", 4,
                        "conducteurId", conducteurId
                ),
                email,
                password
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return ((Number) response.getBody().get("id")).longValue();
    }
}
