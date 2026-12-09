package ma.youcode.covoiturage.repository;

import ma.youcode.covoiturage.entity.Conducteur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ConducteurRepository extends JpaRepository<Conducteur, Long> {

    boolean existsByEmailIgnoreCase(String email);

    List<Conducteur> findByNomContainingIgnoreCaseOrEmailIgnoreCase(
            String nom,
            String email
    );

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);
}

//« JpaRepository nous fournit des méthodes prédéfinies pour effectuer les opérations CRUD sans écrire les requêtes SQL manuellement.
// Cela réduit le code et facilite l'accès à la base de données. »
