package ma.youcode.covoiturage;

import ma.youcode.covoiturage.dto.ConducteurDTO;
import ma.youcode.covoiturage.dto.ConducteurInscriptionDTO;
import ma.youcode.covoiturage.dto.PassagerInscriptionDTO;
import ma.youcode.covoiturage.entity.Conducteur;
import ma.youcode.covoiturage.entity.Passager;
import ma.youcode.covoiturage.entity.RoleUtilisateur;
import ma.youcode.covoiturage.entity.Utilisateur;
import ma.youcode.covoiturage.mapper.ConducteurMapper;
import ma.youcode.covoiturage.mapper.PassagerMapper;
import ma.youcode.covoiturage.repository.ConducteurRepository;
import ma.youcode.covoiturage.repository.PassagerRepository;
import ma.youcode.covoiturage.repository.UtilisateurRepository;
import ma.youcode.covoiturage.service.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuthServiceImplTest {

    private UtilisateurRepository utilisateurRepository;
    private ConducteurRepository conducteurRepository;
    private PassagerRepository passagerRepository;
    private ConducteurMapper conducteurMapper;
    private PassagerMapper passagerMapper;
    private PasswordEncoder passwordEncoder;
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        utilisateurRepository = mock(UtilisateurRepository.class);
        conducteurRepository = mock(ConducteurRepository.class);
        passagerRepository = mock(PassagerRepository.class);
        conducteurMapper = mock(ConducteurMapper.class);
        passagerMapper = mock(PassagerMapper.class);
        passwordEncoder = mock(PasswordEncoder.class);
        authService = new AuthServiceImpl(
                utilisateurRepository,
                conducteurRepository,
                passagerRepository,
                conducteurMapper,
                passagerMapper,
                passwordEncoder
        );

        String encodedPassword = new BCryptPasswordEncoder().encode("motdepasse123");
        when(utilisateurRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(conducteurRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(passagerRepository.existsByEmailIgnoreCase(any())).thenReturn(false);
        when(conducteurRepository.save(any(Conducteur.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(passagerRepository.save(any(Passager.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(passwordEncoder.encode("motdepasse123")).thenReturn(encodedPassword);
    }

    @Test
    void inscrireConducteurHacheLeMotDePasseEtAttribueLeRoleServeur() {
        ConducteurDTO reponse = new ConducteurDTO(
                7L, "Alaoui", "Sara", "sara@example.ma", "0612345678", "PERMIS-7"
        );
        when(conducteurMapper.toDTO(any(Conducteur.class))).thenReturn(reponse);

        ConducteurDTO resultat = authService.inscrireConducteur(new ConducteurInscriptionDTO(
                "Alaoui", "Sara", "Sara@Example.ma", "0612345678", "PERMIS-7", "motdepasse123"
        ));

        assertThat(resultat).isEqualTo(reponse);
        verify(passwordEncoder, times(1)).encode("motdepasse123");
        verify(conducteurRepository).save(any(Conducteur.class));

        var utilisateurCaptor = org.mockito.ArgumentCaptor.forClass(Utilisateur.class);
        verify(utilisateurRepository).save(utilisateurCaptor.capture());
        assertThat(utilisateurCaptor.getValue().getEmail()).isEqualTo("sara@example.ma");
        assertThat(new BCryptPasswordEncoder().matches(
                "motdepasse123", utilisateurCaptor.getValue().getMotDePasse()
        )).isTrue();
        assertThat(utilisateurCaptor.getValue().getRole()).isEqualTo(RoleUtilisateur.CONDUCTEUR);
        assertThat(utilisateurCaptor.getValue().getConducteur()).isNotNull();
        assertThat(utilisateurCaptor.getValue().getPassager()).isNull();
    }

    @Test
    void inscrirePassagerAttribueLeRolePassager() {
        when(passagerMapper.toDTO(any(Passager.class))).thenReturn(
                new ma.youcode.covoiturage.dto.PassagerDTO(
                        9L, "Benali", "Yassine", "yassine@example.ma", "0623456789"
                )
        );

        authService.inscrirePassager(new PassagerInscriptionDTO(
                "Benali", "Yassine", "Yassine@Example.ma", "0623456789", "motdepasse123"
        ));

        var utilisateurCaptor = org.mockito.ArgumentCaptor.forClass(Utilisateur.class);
        verify(utilisateurRepository).save(utilisateurCaptor.capture());
        verify(passwordEncoder, times(1)).encode("motdepasse123");
        assertThat(utilisateurCaptor.getValue().getEmail()).isEqualTo("yassine@example.ma");
        assertThat(new BCryptPasswordEncoder().matches(
                "motdepasse123", utilisateurCaptor.getValue().getMotDePasse()
        )).isTrue();
        assertThat(utilisateurCaptor.getValue().getRole()).isEqualTo(RoleUtilisateur.PASSAGER);
        assertThat(utilisateurCaptor.getValue().getPassager()).isNotNull();
        assertThat(utilisateurCaptor.getValue().getConducteur()).isNull();
    }

    @Test
    void refuserInscriptionQuandEmailEstDejaUtilise() {
        when(utilisateurRepository.existsByEmailIgnoreCase("sara@example.ma")).thenReturn(true);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> authService.inscrireConducteur(new ConducteurInscriptionDTO(
                        "Alaoui", "Sara", "Sara@Example.ma", "0612345678", "PERMIS-7", "motdepasse123"
                ))
        );

        assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        verify(conducteurRepository, never()).save(any());
        verify(utilisateurRepository, never()).save(any());
        verify(passwordEncoder, never()).encode(any());
    }
}
