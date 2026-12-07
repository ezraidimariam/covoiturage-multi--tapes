package ma.youcode.covoiturage.service;

import ma.youcode.covoiturage.dto.ConducteurDTO;
import ma.youcode.covoiturage.dto.ConducteurInscriptionDTO;
import ma.youcode.covoiturage.dto.PassagerDTO;
import ma.youcode.covoiturage.dto.PassagerInscriptionDTO;

public interface AuthService {

    ConducteurDTO inscrireConducteur(ConducteurInscriptionDTO inscription);

    PassagerDTO inscrirePassager(PassagerInscriptionDTO inscription);
}
