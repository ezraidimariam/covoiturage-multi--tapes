package ma.youcode.covoiturage.controller;

import jakarta.validation.Valid;
import ma.youcode.covoiturage.dto.ConducteurDTO;
import ma.youcode.covoiturage.dto.ConducteurInscriptionDTO;
import ma.youcode.covoiturage.dto.PassagerDTO;
import ma.youcode.covoiturage.dto.PassagerInscriptionDTO;
import ma.youcode.covoiturage.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/register")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/conducteur")
    @ResponseStatus(HttpStatus.CREATED)
    public ConducteurDTO inscrireConducteur(@Valid @RequestBody ConducteurInscriptionDTO inscription) {
        return authService.inscrireConducteur(inscription);
    }

    @PostMapping("/passager")
    @ResponseStatus(HttpStatus.CREATED)
    public PassagerDTO inscrirePassager(@Valid @RequestBody PassagerInscriptionDTO inscription) {
        return authService.inscrirePassager(inscription);
    }
}
