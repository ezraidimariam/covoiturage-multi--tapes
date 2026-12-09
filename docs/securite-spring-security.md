# Sécurité de l'API de covoiturage

Ce dossier accompagne la phase de sécurisation du projet avec Spring Security et
HTTP Basic. Il distingue les mécanismes réellement activés dans le mini-POC des
notions présentées uniquement à titre pédagogique.

## Périmètre du mini-POC

- Java 17, Spring Boot 4.1.2 et Spring Security 7.
- Authentification HTTP Basic avec l'adresse e-mail comme identifiant.
- Utilisateurs enregistrés dans PostgreSQL, mots de passe hachés avec BCrypt.
- Inscriptions publiques, routes métier protégées, Swagger public.
- Configuration stateless : le contexte de sécurité n'est pas conservé dans une
  session HTTP.
- Aucun JWT, OAuth2, formulaire de connexion ou mécanisme de session n'est
  implémenté dans cette phase.

L'authentification prouve l'identité du compte. La configuration actuelle
demande une authentification pour les routes métier, mais ne limite pas encore
chaque route selon le rôle : un compte authentifié peut atteindre les routes
protégées. `CONDUCTEUR` et `PASSAGER` sont enregistrés pour identifier le profil
et préparer une éventuelle autorisation plus fine.

## A. Sécurité Web et concepts de base

### Authentification et autorisation

- **Authentification** : vérifier qui fait la requête. Dans ce projet, le client
  fournit l'e-mail et le mot de passe dans l'en-tête HTTP Basic; Spring vérifie
  le mot de passe par rapport à son hash BCrypt.
- **Autorisation** : décider ce que cette identité a le droit de faire. La règle
  actuelle est `authenticated()` pour les routes métier. Une règle ultérieure
  pourrait, par exemple, réserver la publication d'un trajet à son conducteur.

Une authentification réussie ne signifie donc pas automatiquement que l'accès
à chaque action est autorisé.

### Attaques Web courantes

| Attaque | Principe | Mesures et pertinence pour l'API |
|---|---|---|
| Brute force | Essayer de nombreux mots de passe jusqu'à trouver le bon. | Utiliser des mots de passe forts, surveiller les échecs et ajouter du throttling/verrouillage au niveau adapté avant une mise en production. Basic Auth seul n'applique pas de limite de tentatives. |
| XSS | Injecter du script exécuté par le navigateur d'une victime. | Valider les entrées, encoder les sorties dans toute interface HTML et éviter d'insérer des données non fiables dans le DOM. Une API JSON seule réduit les surfaces HTML, mais ne rend pas les clients Web immunisés. |
| CSRF | Amener un navigateur à envoyer une requête avec les identifiants qu'il joint automatiquement. | Les API stateless sans cookie de session désactivent souvent le jeton CSRF. Toutefois, les navigateurs peuvent mémoriser et renvoyer Basic Auth : si une interface navigateur utilise ces identifiants, réévaluer la protection CSRF plutôt que supposer que « stateless » suffit. |
| Session fixation | Faire utiliser à une victime un identifiant de session connu de l'attaquant. | Pour une application stateful, renouveler l'identifiant après authentification. Ce POC n'utilise pas de session de sécurité. |
| Vol de session | Voler un cookie de session valide, par exemple `JSESSIONID`, pour usurper l'utilisateur. | TLS, cookies `Secure`, `HttpOnly`, `SameSite`, durée de vie maîtrisée et révocation. Le POC n'émet pas de cookie de session pour l'authentification. |

### HTTPS et principes de défense

Basic Auth ne chiffre pas les identifiants : Base64 est réversible. HTTPS/TLS
chiffre le transport et doit être imposé avant d'envoyer des identifiants réels.
Le serveur de développement écoute en HTTP; cette configuration locale ne doit
pas être exposée telle quelle sur un réseau non fiable.

- **Defense in Depth** : combiner plusieurs contrôles indépendants : TLS,
  authentification, autorisation, validation, hachage des mots de passe,
  journalisation prudente, limitation des tentatives et mises à jour.
- **Moindre privilège** : accorder uniquement les droits indispensables. Le
  contrôle par rôle n'est pas encore activé sur les routes métier; il ne faut
  donc pas interpréter le rôle stocké comme une autorisation déjà appliquée.
- **Sécurité côté serveur** : les vérifications faites uniquement dans Postman,
  une application Web ou un client mobile peuvent être contournées. L'API doit
  appliquer elle-même l'authentification, les autorisations et les validations.

## B. Architecture moderne de Spring Security

### Composants

- **`DelegatingFilterProxy`** est le filtre Servlet enregistré dans la chaîne
  Web. Il délègue au bean Spring nommé `springSecurityFilterChain`.
- **`FilterChainProxy`** est le point d'entrée de Spring Security. Il choisit la
  première `SecurityFilterChain` correspondant à la requête et en exécute les
  filtres.
- **`SecurityFilterChain`** définit les filtres et règles HTTP. Le projet en
  déclare une dans `SecurityConfig`.
- **`AuthenticationManager`** coordonne l'authentification; l'implémentation
  courante est généralement `ProviderManager`.
- **`AuthenticationProvider`** effectue une vérification concrète. Pour un
  utilisateur chargé depuis la base, `DaoAuthenticationProvider` appelle le
  `UserDetailsService` et vérifie le mot de passe avec le `PasswordEncoder`.
- **`UserDetailsService`** charge le compte par e-mail. Ici,
  `UtilisateurUserDetailsService` appelle
  `UtilisateurRepository.findByEmailIgnoreCase`.
- **`UserDetails`** expose le nom d'utilisateur, le hash BCrypt et les
  autorités au mécanisme de sécurité; ce n'est pas le DTO retourné par l'API.
- **`SecurityContext`** contient l'`Authentication` du traitement courant.
  `SecurityContextHolder` la rend accessible au code de sécurité, normalement
  via une stratégie `ThreadLocal`; le contexte est nettoyé à la fin de la
  requête.
- **Rôles et autorités** : une autorité est une permission exacte, par exemple
  `TRAJET_LECTURE`. Un rôle est une convention d'autorité préfixée par
  `ROLE_`. `.roles("CONDUCTEUR")` produit `ROLE_CONDUCTEUR`; `hasRole("CONDUCTEUR")`
  recherche ce préfixe, tandis que `hasAuthority("ROLE_CONDUCTEUR")` compare
  l'autorité exacte.

`WebSecurityConfigurerAdapter` a été abandonné dans Spring Security 6. La
configuration moderne expose des beans, notamment `SecurityFilterChain`, au
lieu de surcharger cette classe.

### Flux d'une requête sécurisée

```mermaid
sequenceDiagram
    participant C as Client
    participant S as Servlet Container
    participant D as DelegatingFilterProxy
    participant F as FilterChainProxy
    participant SC as SecurityFilterChain
    participant B as BasicAuthenticationFilter
    participant AM as AuthenticationManager
    participant P as AuthenticationProvider
    participant U as UserDetailsService
    participant A as AuthorizationFilter
    participant MVC as DispatcherServlet / API

    C->>S: Requête HTTP
    S->>D: Appel du filtre Spring
    D->>F: Délégation à springSecurityFilterChain
    F->>SC: Sélection de la chaîne correspondante
    SC->>B: Exécution des filtres
    B->>AM: Authentifier les identifiants Basic
    AM->>P: Déléguer la vérification
    P->>U: Charger l'utilisateur par e-mail
    U-->>P: UserDetails + hash BCrypt + autorités
    P-->>B: Authentication réussie ou échec
    B->>A: Contexte établi pour la requête
    A->>A: Vérifier la règle d'accès
    A->>MVC: Continuer si l'accès est permis
    MVC-->>C: Réponse API
```

Sans authentification valide, l'accès à une route protégée est interrompu et
HTTP Basic retourne `401 Unauthorized`. Une identité valide mais insuffisamment
autorisée donnerait normalement `403 Forbidden` si des règles de rôles étaient
ajoutées.

## C. Configuration et gestion des utilisateurs

### Chaîne HTTP du projet

La configuration est déclarée dans
[`SecurityConfig`](../src/main/java/ma/youcode/covoiturage/config/SecurityConfig.java).
Sa forme essentielle est :

```java
@Bean
SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    return http
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(session ->
                    session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .formLogin(form -> form.disable())
            .logout(logout -> logout.disable())
            .authorizeHttpRequests(authorize -> authorize
                    .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                    .requestMatchers(
                            "/api/auth/**",
                            "/swagger-ui.html",
                            "/swagger-ui/**",
                            "/v3/api-docs/**"
                    ).permitAll()
                    .anyRequest().authenticated()
            )
            .httpBasic(Customizer.withDefaults())
            .build();
}
```

Le dispatch de type `ERROR` est autorisé pour laisser Spring Boot formater les
erreurs HTTP (par exemple `409`) sans transformer la réponse en `401`. Il ne
rend pas une requête directe `GET /error` publique. Les erreurs ne doivent pas
inclure de secrets.

`cors(Customizer.withDefaults())` active l'intégration CORS de Spring Security,
mais le projet ne définit pas ici de liste d'origines autorisées. Une politique
CORS précise doit être configurée seulement lorsque les origines clientes sont
connues; CORS ne remplace jamais l'authentification.

### `PasswordEncoder` et BCrypt

BCrypt est un algorithme adaptatif de **hachage**, pas du chiffrement
réversible. Il utilise un sel aléatoire inclus dans la chaîne encodée; deux
hachages du même mot de passe peuvent donc être différents. La vérification
utilise `matches(motDePasseSaisi, hashEnBase)`, et non une comparaison de chaînes
ni un ré-encodage suivi d'une égalité.

```java
@Bean
PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
}
```

À l'inscription, le service appelle `encode()` une seule fois avant la
sauvegarde. À l'authentification, Spring appelle `matches()`. Le mot de passe
en clair ne doit être ni stocké, ni retourné, ni écrit dans les logs; ne jamais
journaliser l'en-tête `Authorization`.

### Chargement des comptes

`InMemoryUserDetailsManager` convient à une démonstration ou à des comptes
statiques; les comptes disparaissent au redémarrage et ne viennent pas de
PostgreSQL. Le POC utilise plutôt un service personnalisé:

```java
Utilisateur utilisateur = utilisateurRepository.findByEmailIgnoreCase(email)
        .orElseThrow(() -> new UsernameNotFoundException("Identifiants invalides."));

return User.withUsername(utilisateur.getEmail())
        .password(utilisateur.getMotDePasse())
        .roles(utilisateur.getRole().name())
        .build();
```

L'entité `Utilisateur` lie l'e-mail, le hash, le rôle et un profil conducteur
ou passager. Les DTO d'inscription imposent les champs obligatoires, un e-mail
valide et au moins huit caractères pour le mot de passe. Le service normalise
l'e-mail, vérifie son unicité dans les comptes et profils, puis choisit le rôle
selon la route d'inscription; le client ne choisit pas le rôle.

### Pipeline de vérification du mot de passe

```mermaid
flowchart LR
    R[Inscription: mot de passe en clair reçu par TLS] --> E[PasswordEncoder.encode]
    E --> H[Hash BCrypt avec sel]
    H --> DB[(PostgreSQL: hash + rôle + profil)]
    L[Connexion Basic: mot de passe reçu par TLS] --> U[UserDetailsService charge le hash]
    DB --> U
    U --> M[PasswordEncoder.matches]
    L --> M
    M -->|correspond| OK[Authentication authentifiée]
    M -->|ne correspond pas| KO[401 Unauthorized]
```

## D. HTTP Basic et sécurisation de l'API

### En-tête et encodage

HTTP Basic transmet l'identifiant et le mot de passe sous la forme
`email:motDePasse`, puis encode ces octets en Base64 :

```http
Authorization: Basic <Base64(email:motDePasse)>
```

Base64 est un **encodage**, pas un chiffrement : toute personne qui intercepte
la valeur peut la décoder. Utiliser uniquement sur HTTPS. En Postman,
sélectionner **Authorization → Basic Auth**, saisir l'e-mail et le mot de passe;
Postman construit l'en-tête. Ne pas coller de vrais identifiants dans un dépôt,
un ticket ou des logs.

### Authentification par requête

`BasicAuthenticationFilter` lit l'en-tête, décode les identifiants et demande
leur authentification. Si l'e-mail n'existe pas ou si le mot de passe ne
correspond pas, la requête protégée reçoit `401`. Si elle réussit, le contexte
est utilisé pour la requête courante; avec `STATELESS`, le client doit envoyer
à nouveau l'en-tête lors de chaque requête.

```mermaid
sequenceDiagram
    participant Client as Postman / Client API
    participant Basic as BasicAuthenticationFilter
    participant Manager as AuthenticationManager
    participant Provider as DaoAuthenticationProvider
    participant Service as UserDetailsService
    participant DB as PostgreSQL
    participant API as Endpoint protégé

    Client->>Basic: Authorization: Basic Base64(email:motDePasse)
    Basic->>Basic: Décoder Base64 (pas déchiffrer)
    Basic->>Manager: UsernamePasswordAuthenticationToken
    Manager->>Provider: Authentifier
    Provider->>Service: Charger par e-mail
    Service->>DB: Lire le compte et le hash
    DB-->>Service: UserDetails
    Provider->>Provider: PasswordEncoder.matches
    alt Identifiants valides
        Provider-->>Basic: Authentication authentifiée
        Basic->>API: Continuer la chaîne
        API-->>Client: Réponse autorisée
    else Identifiants invalides
        Basic-->>Client: 401 Unauthorized
    end
```

### Limites

- Le client renvoie les identifiants à chaque requête; un mot de passe volé
  reste utilisable jusqu'à sa modification.
- Basic Auth n'apporte ni renouvellement de jeton, ni révocation par jeton, ni
  MFA, ni limitation des tentatives.
- Le chiffrement TLS, la gestion des secrets clients, la surveillance et la
  protection contre les tentatives répétées restent indispensables.
- Pour un système professionnel, choisir le mécanisme selon les clients et les
  exigences; ce POC ne met pas en place une autre méthode.

## E. Notions documentées uniquement : CSRF, CORS, sessions et Form Login

### CSRF

Une attaque CSRF exploite un navigateur qui joint automatiquement des
identifiants à une requête forgée. Les applications stateful avec cookie de
session utilisent généralement un jeton CSRF imprévisible associé à la session,
à renvoyer dans les requêtes modifiant l'état.

Le POC désactive CSRF car l'API est conçue comme stateless et les clients
démonstration envoient explicitement l'en-tête Basic. **Ce choix doit être
réévalué si un navigateur utilise Basic Auth** : un navigateur peut mémoriser et
renvoyer automatiquement ces identifiants, ce qui réintroduit un risque CSRF.

### CORS et Same-Origin Policy

La **Same-Origin Policy** restreint les scripts d'une origine (schéma, hôte et
port) qui tentent de lire les réponses d'une autre origine. CORS permet au
serveur d'indiquer explicitement les origines, méthodes et en-têtes permis; ce
n'est ni un contrôle d'identité ni un remplacement de l'authentification.

Pour une requête non simple, le navigateur peut d'abord envoyer un
`OPTIONS` **preflight** avec `Origin`,
`Access-Control-Request-Method` et éventuellement
`Access-Control-Request-Headers`. La réponse doit autoriser précisément le
client attendu. Dans ce projet, l'intégration CORS est activée dans la chaîne,
mais aucune liste d'origines n'est définie par `SecurityConfig`.

### Sessions, fixation, remember-me et logout

Une application stateful conserve typiquement un `SecurityContext` dans une
session serveur et renvoie un cookie `JSESSIONID`. Après connexion, la
protection contre la fixation renouvelle l'identifiant de session pour éviter
qu'un identifiant prévisible avant connexion reste valable. `remember-me`
prolonge l'authentification au-delà de la session, avec des risques et une
durée de vie à contrôler. Un logout stateful invalide la session/cookie et
efface le contexte.

Ces mécanismes ne sont **pas activés** dans le mini-POC : `STATELESS`, form
login désactivé et logout désactivé. Un appel de logout n'est donc pas nécessaire
pour terminer une session Basic; le client cesse d'envoyer les identifiants.

### Form Login comparé à HTTP Basic

Avec Form Login, `UsernamePasswordAuthenticationFilter` traite le formulaire
(souvent `POST /login`), transmet les identifiants à `AuthenticationManager`,
qui délègue à un `AuthenticationProvider`. Après succès, le contexte est
sauvegardé dans une session HTTP et le navigateur reçoit un `JSESSIONID`; le
serveur redirige vers l'URL de succès. En cas d'échec, il redirige vers l'URL
d'échec. Le logout invalide généralement cette session.

```mermaid
sequenceDiagram
    participant B as Navigateur
    participant F as UsernamePasswordAuthenticationFilter
    participant M as AuthenticationManager
    participant P as AuthenticationProvider
    participant S as SecurityContext + Session
    participant API as Application

    B->>F: POST /login (identifiants du formulaire)
    F->>M: Authentifier
    M->>P: Vérifier l'utilisateur et le mot de passe
    P-->>M: Succès ou échec
    alt Connexion réussie
        M-->>F: Authentication
        F->>S: Sauvegarder SecurityContext en session
        S-->>B: Set-Cookie: JSESSIONID=...
        F-->>B: Redirection vers loginSuccess
        B->>API: Requête suivante avec JSESSIONID
    else Échec
        F-->>B: Redirection vers loginFailure
    end
```

| Form Login | HTTP Basic du mini-POC |
|---|---|
| Formulaire et redirections navigateur. | En-tête `Authorization` à chaque requête. |
| Généralement stateful, contexte dans une session et cookie `JSESSIONID`. | Stateless ici, pas de contexte de sécurité stocké en session. |
| CSRF généralement pertinent pour les actions utilisant la session. | CSRF désactivé dans ce POC API; réévaluer pour des clients navigateur. |
| Non configuré dans le projet. | Activé avec `.httpBasic(...)`. |

## Tests et démonstration

Les tests automatisés couvrent les scénarios fonctionnels de sécurité. Pour les
exécuter dans le dépôt :

```powershell
.\mvnw.cmd test
```

| Scénario du cahier des charges | Résultat attendu |
|---|---|
| Inscription conducteur valide | `201 Created`, sans mot de passe dans la réponse |
| Inscription passager valide | `201 Created`, sans mot de passe dans la réponse |
| E-mail déjà utilisé | `409 Conflict` |
| Champs obligatoires invalides/manquants | `400 Bad Request` |
| Vérification PostgreSQL | rôle attendu et hash BCrypt vérifié par `matches()` |
| Endpoint protégé, identifiants valides | `200 OK` |
| Endpoint protégé sans authentification | `401 Unauthorized` |
| Endpoint protégé, mauvais mot de passe ou e-mail inconnu | `401 Unauthorized` |
| Swagger et OpenAPI sans authentification | accès public |

Exemple PowerShell pour créer un conducteur (le serveur doit être démarré) :

```powershell
$body = @{
  nom = "Test"
  prenom = "Sara"
  email = "sara.unique@example.ma"
  telephone = "0612345678"
  numeroPermis = "PERMIS-TEST-1"
  motDePasse = "MotDePasse123"
} | ConvertTo-Json

Invoke-RestMethod -Method Post `
  -Uri "http://localhost:8082/api/auth/register/conducteur" `
  -ContentType "application/json" -Body $body

curl.exe -i -u "sara.unique@example.ma:MotDePasse123" `
  "http://localhost:8082/api/conducteurs"
```

Ne pas réutiliser cet e-mail si le compte existe déjà. Postman réalise la même
requête en choisissant **Authorization → Basic Auth** pour l'endpoint protégé.

## Références officielles

- [Spring Security — Servlet Architecture](https://docs.spring.io/spring-security/reference/servlet/architecture.html)
- [Spring Security — Authentication Architecture](https://docs.spring.io/spring-security/reference/servlet/authentication/architecture.html)
- [Spring Security — HTTP Basic](https://docs.spring.io/spring-security/reference/servlet/authentication/passwords/basic.html)
- [Spring Security — Password Storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html)
- [Spring Security — CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html)
- [Spring Security — CORS](https://docs.spring.io/spring-security/reference/servlet/integrations/cors.html)
