package ma.youcode.covoiturage;

import ma.youcode.covoiturage.entity.RoleUtilisateur;
import ma.youcode.covoiturage.entity.Utilisateur;
import ma.youcode.covoiturage.repository.UtilisateurRepository;
import ma.youcode.covoiturage.service.UtilisateurUserDetailsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CovoiturageApplicationTests {

    private UtilisateurRepository utilisateurRepository;
    private UtilisateurUserDetailsService userDetailsService;
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        utilisateurRepository = mock(UtilisateurRepository.class);
        userDetailsService = new UtilisateurUserDetailsService(utilisateurRepository);
        passwordEncoder = new BCryptPasswordEncoder();

        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setEmail("conducteur.postman@test.ma");
        utilisateur.setMotDePasse(passwordEncoder.encode("Password123"));
        utilisateur.setRole(RoleUtilisateur.CONDUCTEUR);
        when(utilisateurRepository.findByEmailIgnoreCase("conducteur.postman@test.ma"))
                .thenReturn(Optional.of(utilisateur));
    }

    @Test
    void detailsDuCompteContiennentLeHashBcryptEtAutoriteDeriveeDuRole() {
        var user = userDetailsService.loadUserByUsername("conducteur.postman@test.ma");

        assertThat(passwordEncoder.matches("Password123", user.getPassword())).isTrue();
        assertThat(user.getAuthorities())
                .extracting("authority")
                .containsExactly("ROLE_CONDUCTEUR");
    }

}
