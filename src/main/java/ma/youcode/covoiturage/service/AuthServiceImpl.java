package ma.youcode.covoiturage.service;

import ma.youcode.covoiturage.dto.ConducteurDTO;
import ma.youcode.covoiturage.dto.ConducteurInscriptionDTO;
import ma.youcode.covoiturage.dto.PassagerDTO;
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
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

@Service
public class AuthServiceImpl implements AuthService {

    private final UtilisateurRepository utilisateurRepository;
    private final ConducteurRepository conducteurRepository;
    private final PassagerRepository passagerRepository;
    private final ConducteurMapper conducteurMapper;
    private final PassagerMapper passagerMapper;
    private final PasswordEncoder passwordEncoder;

    public AuthServiceImpl(
            UtilisateurRepository utilisateurRepository,
            ConducteurRepository conducteurRepository,
            PassagerRepository passagerRepository,
            ConducteurMapper conducteurMapper,
            PassagerMapper passagerMapper,
            PasswordEncoder passwordEncoder) {
        this.utilisateurRepository = utilisateurRepository;
        this.conducteurRepository = conducteurRepository;
        this.passagerRepository = passagerRepository;
        this.conducteurMapper = conducteurMapper;
        this.passagerMapper = passagerMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public ConducteurDTO inscrireConducteur(ConducteurInscriptionDTO inscription) {
        String email = normaliserEmail(inscription.email());
        verifierEmailDisponible(email);

        Conducteur conducteur = new Conducteur();
        conducteur.setNom(inscription.nom().trim());
        conducteur.setPrenom(inscription.prenom().trim());
        conducteur.setEmail(email);
        conducteur.setTelephone(inscription.telephone().trim());
        conducteur.setNumeroPermis(inscription.numeroPermis().trim());
        Conducteur conducteurEnregistre = conducteurRepository.save(conducteur);

        Utilisateur utilisateur = creerUtilisateur(email, inscription.motDePasse(), RoleUtilisateur.CONDUCTEUR);
        utilisateur.setConducteur(conducteurEnregistre);
        utilisateurRepository.save(utilisateur);

        return conducteurMapper.toDTO(conducteurEnregistre);
    }

    @Override
    @Transactional
    public PassagerDTO inscrirePassager(PassagerInscriptionDTO inscription) {
        String email = normaliserEmail(inscription.email());
        verifierEmailDisponible(email);

        Passager passager = new Passager();
        passager.setNom(inscription.nom().trim());
        passager.setPrenom(inscription.prenom().trim());
        passager.setEmail(email);
        passager.setTelephone(inscription.telephone().trim());
        Passager passagerEnregistre = passagerRepository.save(passager);

        Utilisateur utilisateur = creerUtilisateur(email, inscription.motDePasse(), RoleUtilisateur.PASSAGER);
        utilisateur.setPassager(passagerEnregistre);
        utilisateurRepository.save(utilisateur);

        return passagerMapper.toDTO(passagerEnregistre);
    }

    private Utilisateur creerUtilisateur(String email, String motDePasse, RoleUtilisateur role) {
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setEmail(email);
        utilisateur.setMotDePasse(passwordEncoder.encode(motDePasse));
        utilisateur.setRole(role);
        return utilisateur;
    }

    private void verifierEmailDisponible(String email) {
        if (utilisateurRepository.existsByEmailIgnoreCase(email)
                || conducteurRepository.existsByEmailIgnoreCase(email)
                || passagerRepository.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cette adresse e-mail est déjà utilisée.");
        }
    }

    private String normaliserEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
