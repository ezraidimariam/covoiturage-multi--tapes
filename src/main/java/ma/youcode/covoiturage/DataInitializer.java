package ma.youcode.covoiturage;

import ma.youcode.covoiturage.entity.*;
import ma.youcode.covoiturage.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Inserts a small, repeatable Moroccan carpooling dataset for local API testing. */
@Component
@Profile("dev")
public class DataInitializer implements CommandLineRunner {
    private final ConducteurRepository conducteurs;
    private final VehiculeRepository vehicules;
    private final TrajetRepository trajets;
    private final PassagerRepository passagers;
    private final PointArretRepository points;
    private final ReservationRepository reservations;
    private final UtilisateurRepository utilisateurs;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(ConducteurRepository conducteurs, VehiculeRepository vehicules,
                           TrajetRepository trajets, PassagerRepository passagers,
                           PointArretRepository points, ReservationRepository reservations,
                           UtilisateurRepository utilisateurs, PasswordEncoder passwordEncoder) {
        this.conducteurs = conducteurs;
        this.vehicules = vehicules;
        this.trajets = trajets;
        this.passagers = passagers;
        this.points = points;
        this.reservations = reservations;
        this.utilisateurs = utilisateurs;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        Conducteur sara = conducteur("sara.elmansouri@test.ma", "El Mansouri", "Sara", "0612345678", "PERMIS-TEST-001");
        Conducteur yassine = conducteur("yassine.bennani@test.ma", "Bennani", "Yassine", "0623456789", "PERMIS-TEST-002");
        Conducteur postman = conducteur(
                "conducteur.postman@test.ma", "Postman", "Conducteur", "0670000001", "PERMIS-POSTMAN-001"
        );
        creerUtilisateurDemo(postman);

        Vehicule dacia = vehicule("TEST-001", "Dacia", "Logan", "Blanche", 4, sara);
        Vehicule peugeot = vehicule("TEST-002", "Peugeot", "208", "Grise", 3, yassine);

        Trajet casaRabat = trajet("Casablanca", "Rabat", LocalDateTime.now().plusDays(2).withHour(9).withMinute(0), 3, sara, dacia);
        ajouterPoints(casaRabat, List.of("Casablanca", "Mohammedia", "Rabat"), new String[]{"0.00", "25.00", "45.00"});

        Trajet marrakechCasa = trajet("Marrakech", "Casablanca", LocalDateTime.now().plusDays(3).withHour(8).withMinute(30), 2, yassine, peugeot);
        ajouterPoints(marrakechCasa, List.of("Marrakech", "Settat", "Casablanca"), new String[]{"0.00", "50.00", "90.00"});

        Passager imane = passager("imane.test@test.ma", "Alaoui", "Imane", "0634567890");
        if (!reservations.existsByPassager_IdAndTrajet_IdAndStatut(imane.getId(), casaRabat.getId(), StatutReservation.CONFIRMEE)) {
            Reservation reservation = new Reservation();
            reservation.setPassager(imane);
            reservation.setTrajet(casaRabat);
            reservation.setPointMontee(casaRabat.getPointsArret().get(0));
            reservation.setPointDescente(casaRabat.getPointsArret().get(2));
            reservation.setNombrePlaces(1);
            reservation.setMontantTotal(new BigDecimal("45.00"));
            reservation.setDateReservation(LocalDateTime.now());
            reservation.setStatut(StatutReservation.CONFIRMEE);
            reservations.save(reservation);
        }
    }

    private void creerUtilisateurDemo(Conducteur conducteur) {
        Utilisateur utilisateur = utilisateurs.findByEmailIgnoreCase(conducteur.getEmail())
                .orElseGet(Utilisateur::new);
        utilisateur.setEmail(conducteur.getEmail());
        utilisateur.setMotDePasse(passwordEncoder.encode("Password123"));
        utilisateur.setRole(RoleUtilisateur.CONDUCTEUR);
        utilisateur.setConducteur(conducteur);
        utilisateurs.save(utilisateur);
    }

    private Conducteur conducteur(String email, String nom, String prenom, String telephone, String permis) {
        return conducteurs.findAll().stream().filter(c -> email.equals(c.getEmail())).findFirst().orElseGet(() -> {
            Conducteur c = new Conducteur();
            c.setEmail(email); c.setNom(nom); c.setPrenom(prenom); c.setTelephone(telephone); c.setNumeroPermis(permis);
            return conducteurs.save(c);
        });
    }

    private Vehicule vehicule(String immatriculation, String marque, String modele, String couleur, int capacite, Conducteur conducteur) {
        return vehicules.findAll().stream().filter(v -> immatriculation.equals(v.getImmatriculation())).findFirst().orElseGet(() -> {
            Vehicule v = new Vehicule();
            v.setImmatriculation(immatriculation); v.setMarque(marque); v.setModele(modele); v.setCouleur(couleur);
            v.setCapacite(capacite); v.setConducteur(conducteur);
            return vehicules.save(v);
        });
    }

    private Trajet trajet(String depart, String arrivee, LocalDateTime date, int places, Conducteur conducteur, Vehicule vehicule) {
        return trajets.findAll().stream().filter(t -> depart.equals(t.getVilleDepart()) && arrivee.equals(t.getVilleArrivee())
                && t.getConducteur().getId().equals(conducteur.getId())).findFirst().orElseGet(() -> {
            Trajet t = new Trajet();
            t.setVilleDepart(depart); t.setVilleArrivee(arrivee); t.setDateDepart(date);
            t.setPlacesProposees(places); t.setStatut(StatutTrajet.PUBLIE); t.setConducteur(conducteur); t.setVehicule(vehicule);
            return trajets.save(t);
        });
    }

    private void ajouterPoints(Trajet trajet, List<String> villes, String[] tarifs) {
        if (!trajet.getPointsArret().isEmpty()) return;
        for (int i = 0; i < villes.size(); i++) {
            PointArret point = new PointArret();
            point.setVille(villes.get(i)); point.setOrdre(i + 1);
            point.setHeurePassage(trajet.getDateDepart().plusHours(i));
            point.setPrixDepuisDepart(new BigDecimal(tarifs[i])); point.setTrajet(trajet);
            points.save(point);
            trajet.getPointsArret().add(point);
        }
    }

    private Passager passager(String email, String nom, String prenom, String telephone) {
        return passagers.findAll().stream().filter(p -> email.equals(p.getEmail())).findFirst().orElseGet(() -> {
            Passager p = new Passager();
            p.setEmail(email); p.setNom(nom); p.setPrenom(prenom); p.setTelephone(telephone);
            return passagers.save(p);
        });
    }
}
