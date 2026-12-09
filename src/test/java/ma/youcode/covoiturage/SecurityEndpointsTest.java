package ma.youcode.covoiturage;

import ma.youcode.covoiturage.controller.AuthController;
import ma.youcode.covoiturage.controller.ConducteurController;
import ma.youcode.covoiturage.dto.PassagerDTO;
import ma.youcode.covoiturage.entity.Conducteur;
import ma.youcode.covoiturage.entity.RoleUtilisateur;
import ma.youcode.covoiturage.entity.Utilisateur;
import ma.youcode.covoiturage.mapper.ConducteurMapper;
import ma.youcode.covoiturage.repository.UtilisateurRepository;
import ma.youcode.covoiturage.service.AuthService;
import ma.youcode.covoiturage.service.ConducteurService;
import ma.youcode.covoiturage.service.ReservationService;
import ma.youcode.covoiturage.service.UtilisateurUserDetailsService;
import ma.youcode.covoiturage.config.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.http.HttpStatus.CONFLICT;

@WebMvcTest(
        controllers = {AuthController.class, ConducteurController.class},
        properties = "spring.docker.compose.enabled=false"
)
@ImportAutoConfiguration({
        SecurityAutoConfiguration.class,
        ServletWebSecurityAutoConfiguration.class,
        SecurityFilterAutoConfiguration.class
})
@Import({SecurityConfig.class, UtilisateurUserDetailsService.class})
class SecurityEndpointsTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private ConducteurService conducteurService;

    @MockitoBean
    private ReservationService reservationService;

    @MockitoBean
    private ConducteurMapper conducteurMapper;

    @MockitoBean
    private UtilisateurRepository utilisateurRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void configurerUtilisateur() {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setEmail("conducteur@example.ma");
        utilisateur.setMotDePasse(passwordEncoder.encode("motdepasse123"));
        utilisateur.setRole(RoleUtilisateur.CONDUCTEUR);
        when(utilisateurRepository.findByEmailIgnoreCase("conducteur@example.ma"))
                .thenReturn(Optional.of(utilisateur));
    }

    @Test
    void inscriptionConducteurValideEstPubliqueEtNeRetournePasLeMotDePasse() throws Exception {
        when(authService.inscrireConducteur(any())).thenReturn(
                new ma.youcode.covoiturage.dto.ConducteurDTO(
                        1L, "Benali", "Imane", "imane@example.ma", "0611223344", "PERMIS-TEST-1"
                )
        );

        mockMvc.perform(post("/api/auth/register/conducteur")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "nom": "Benali",
                                  "prenom": "Imane",
                                  "email": "imane@example.ma",
                                  "telephone": "0611223344",
                                  "numeroPermis": "PERMIS-TEST-1",
                                  "motDePasse": "motdepasse123"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("imane@example.ma"))
                .andExpect(jsonPath("$.motDePasse").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void inscriptionValideEstPubliqueEtNeRetournePasLeMotDePasse() throws Exception {
        when(authService.inscrirePassager(any())).thenReturn(
                new PassagerDTO(1L, "Benali", "Imane", "imane@example.ma", "0611223344")
        );

        mockMvc.perform(post("/api/auth/register/passager")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "nom": "Benali",
                                  "prenom": "Imane",
                                  "email": "imane@example.ma",
                                  "telephone": "0611223344",
                                  "motDePasse": "motdepasse123"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("imane@example.ma"))
                .andExpect(jsonPath("$.motDePasse").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void inscriptionAvecChampsObligatoiresManquantsRetourne400() throws Exception {
        mockMvc.perform(post("/api/auth/register/passager")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "nom": "",
                                  "prenom": "Imane",
                                  "email": "email-invalide",
                                  "telephone": "0611223344",
                                  "motDePasse": "court"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void emailDejaUtiliseRetourne409() throws Exception {
        when(authService.inscrirePassager(any()))
                .thenThrow(new ResponseStatusException(CONFLICT, "Adresse déjà utilisée."));

        mockMvc.perform(post("/api/auth/register/passager")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {
                                  "nom": "Benali",
                                  "prenom": "Imane",
                                  "email": "imane@example.ma",
                                  "telephone": "0611223344",
                                  "motDePasse": "motdepasse123"
                                }
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    void ressourceMetierSansAuthentificationRetourne401() throws Exception {
        mockMvc.perform(get("/api/conducteurs"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void mauvaisMotDePasseRetourne401EtIdentifiantsValidesAtteignentLeControleur() throws Exception {
        when(conducteurService.lister()).thenReturn(List.of());

        mockMvc.perform(get("/api/conducteurs")
                        .with(httpBasic("conducteur@example.ma", "incorrect")))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/conducteurs")
                        .with(httpBasic("conducteur@example.ma", "motdepasse123")))
                .andExpect(status().isOk());
    }

    @Test
    void emailInexistantRetourne401() throws Exception {
        mockMvc.perform(get("/api/conducteurs")
                        .with(httpBasic("inexistant@example.ma", "motdepasse123")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void ressourceAbsenteAvecAuthentificationRetourne404() throws Exception {
        when(conducteurService.chercherParId(999L)).thenReturn(null);

        mockMvc.perform(get("/api/conducteurs/999")
                        .with(user("conducteur@example.ma").roles("CONDUCTEUR")))
                .andExpect(status().isNotFound());
    }

}
