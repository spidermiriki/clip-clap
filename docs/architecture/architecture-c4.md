# Architecture — monolithe modulaire et modèle C4 (IcePanel)

Projet **Clic & Clap** — Derouck Arredondo Francisco Homero · Dassi Kouam Gedeon
Version 1.9 — Décembre 2026

## Choix d'architecture

Clic & Clap est un **monolithe modulaire** : un seul projet Spring Boot, compilé en un seul `.jar`, déployé comme un seul processus et connecté à une seule base PostgreSQL. Le code est découpé par **domaine métier** (modules `users`, `creators`, `offerings`, `bookings`, `reputation`, `moderation`, `catalog`, `admin`).

Conventions **Spring Modulith** (cours, chapitre 5) :

- chaque module est un **sous-package direct** du package principal (ex. `be.heh.clipclap.bookings`) ;
- les types placés **à la racine** du module forment son API (interfaces comme `BookingApi`, records, l'événement `BookingStatusChanged`) ;
- tout le reste (contrôleur, service, repository `JdbcClient`) va dans le sous-package **`internal`** et reste invisible pour les autres modules ;
- les dépendances entre modules forment un **graphe sans cycle** ;
- les modules s'appellent par leur **API publique** quand une réponse immédiate est nécessaire (ex. vérifier qu'un créneau est libre) ; un seul **événement** circule : `BookingStatusChanged`, publié par `bookings` (`ApplicationEventPublisher.publishEvent`) à chaque changement de statut et écouté par `reputation` avec `@TransactionalEventListener`, après le commit et dans sa propre transaction (`REQUIRES_NEW`). Le module d'événements de Spring Modulith (`@ApplicationModuleListener`, publication persistée) n'est pas utilisé ;
- la structure est vérifiée par un test `ApplicationModules.of(ClipclapApplication.class).verify()` (cycles + visibilité).

Les diagrammes officiels sont réalisés dans **IcePanel** (outil imposé), en reprenant les conventions de l'exemple **PubNotify** fourni par l'enseignant. Ce document sert de référence pour les saisir ; les blocs Mermaid ne sont qu'un aperçu lisible sur GitHub.

**Diagrammes IcePanel** : [https://s.icepanel.io/LhJJxAELCMfdkx/YeYM](https://s.icepanel.io/LhJJxAELCMfdkx/YeYM)
> L'essai IcePanel est terminé : les captures PNG de `docs/architecture/` datent d'octobre 2026 et ne peuvent plus être régénérées. Quand une capture diffère du code (signalé sous chaque capture), **les tableaux et les blocs Mermaid de ce document font foi**.

| Niveau | Diagramme | Question à laquelle il répond |
|--------|-----------|-------------------------------|
| 1 | Contexte | Qui utilise Clic & Clap et avec quels systèmes externes communique-t-il ? |
| 2 | Conteneurs | De quelles applications et bases de données le système est-il composé ? (on y voit le monolithe : une seule boîte backend) |
| 3a | Modules du monolithe | Quels modules composent le monolithe et qui appelle qui ? |
| 3b | Réservation | Comment une réservation est-elle créée, confirmée et expirée ? |
| 3c | Consultation et réputation | Comment `catalog` agrège les données publiques et comment `reputation` calcule les badges ? |
| 3d | Administration et modération | Comment l'admin valide les créateurs et traite les signalements ? |
| 4 | Code (facultatif) | Quelles classes composent le module `bookings` ? |
| — | Déploiement | Sur quoi chaque conteneur tourne-t-il (local et en ligne) ? |

**Conventions reprises de PubNotify**

- Chaque acteur porte une courte description sous son nom.
- **Statut IcePanel** : `Live` pour ce qui est prévu dans le cahier des charges, `Future` (petit cercle violet pointillé dans l'exemple) pour ce qui n'est pas encore validé. Dans la v1.0, tout est `Live` : le service d'e-mails, longtemps `Future`, a été retiré du périmètre (#178).
- Composants du niveau 3 : technologie `Component: Spring Framework`, conteneur Backend `App: Spring Boot`.
- Les systèmes externes indiquent leur technologie : `External system: <techno>`.
- Les Apps et Stores indiquent leur technologie : `App: React`, `Store: PostgreSQL`.
- Les flèches portent un verbe court en français.


---

## Niveau 1 — Contexte

### Éléments

| Nom | Type IcePanel | Description / technologie |
|-----|---------------|---------------------------|
| Visiteur | Actor | Parcourt la galerie, filtre les créateurs et consulte leurs profils |
| Client | Actor | Réserve une ou plusieurs prestations, suit ses réservations et laisse des avis |
| Créateur | Actor | Présente son portfolio, définit ses prestations et son agenda, traite les réservations |
| Administrateur | Actor | Valide les créateurs, modère les signalements et gère les catégories |
| Clic & Clap | System | Plateforme web de réservation de photographes et vidéastes |
| Stockage des photos | External system | `External system: Cloudinary` |
| Fournisseur d'identité | External system | `External system: Zitadel` (OIDC) : inscription, connexion et rôles ; aucun mot de passe n'est stocké dans Clic & Clap |

### Relations

| De | Vers | Libellé |
|----|------|---------|
| Visiteur | Clic & Clap | Parcourt, consulte les profils, s'inscrit |
| Client | Clic & Clap | Réserve, annule, laisse un avis, signale |
| Créateur | Clic & Clap | Gère son profil, son agenda et ses réservations |
| Administrateur | Clic & Clap | Valide, modère, gère les catégories |
| Clic & Clap | Stockage des photos | Stocke et diffuse les photos des portfolios |
| Clic & Clap | Fournisseur d'identité | Authentifie l'utilisateur, lit et attribue son rôle |

```mermaid
C4Context
  title Clic & Clap — Contexte
  Person(visiteur, "Visiteur", "Parcourt la galerie et consulte les profils")
  Person(client, "Client", "Réserve, suit ses réservations, laisse des avis")
  Person(createur, "Créateur", "Portfolio, prestations, agenda, réservations")
  Person(admin, "Administrateur", "Valide, modère, gère les catégories")
  System(cc, "Clic & Clap", "Plateforme de réservation de créateurs visuels")
  System_Ext(cloudinary, "Stockage des photos", "Cloudinary")
  System_Ext(idp, "Fournisseur d'identité", "Zitadel (OIDC)")
  Rel(visiteur, cc, "Parcourt, consulte, s'inscrit")
  Rel(client, cc, "Réserve, annule, laisse un avis")
  Rel(createur, cc, "Gère profil, agenda, réservations")
  Rel(admin, cc, "Valide, modère")
  Rel(cc, cloudinary, "Stocke et diffuse les photos")
  Rel(cc, idp, "Authentifie, lit et attribue le rôle")
```

> Capture IcePanel — vue d'ensemble : acteurs, système Clic & Clap et systèmes externes.
>
> ![Niveau 1 — Contexte](niveau1-contexte.png)
>
> ⚠️ Capture d'octobre 2026 : elle montre encore le service d'e-mails (Brevo) et Google comme fournisseur d'identité. En v1.0, le fournisseur d'identité est Zitadel et il n'y a pas de service d'e-mails (#178) : le tableau et le bloc Mermaid ci-dessus font foi.

---

## Niveau 2 — Conteneurs

Zoom sur la boîte **Clic & Clap**. Il n'y a **qu'une seule boîte backend** : c'est ce qui montre que l'application est un monolithe.

### Éléments à l'intérieur de Clic & Clap

| Nom | Type IcePanel | Technologie | Description |
|-----|---------------|-------------|-------------|
| Static content | App | `App: Folder Website` (build Vite) | Fichiers HTML/JS/CSS du frontend après build ; en production, hébergés séparément sur Vercel (#5) |
| UI | App | `App: React` | Interface web exécutée dans le navigateur |
| Backend | App | `App: Spring Boot` | **Monolithe modulaire** (un seul `.jar`) : API REST, sécurité, tâches planifiées |
| Database | Store | `Store: PostgreSQL` | Utilisateurs, profils, albums, prestations, créneaux, réservations, avis, signalements |

### Relations

| De | Vers | Libellé |
|----|------|---------|
| Acteurs | Static content | Charge l'interface utilisateur à partir de |
| Static content | UI | Fournit |
| Acteurs | UI | Utilise |
| UI | Backend | Envoie des requêtes REST (JSON / HTTPS, CORS) |
| Backend | Database | Lit et écrit dans (JDBC — `JdbcClient`) |
| UI | Stockage des photos | Envoie les photos (upload direct signé) et les affiche |
| Backend | Stockage des photos | Signe les uploads, supprime les médias |
| UI | Fournisseur d'identité | Redirige vers la connexion et l'inscription (OIDC avec PKCE) |
| Backend | Fournisseur d'identité | Vérifie la signature et l'audience des jetons, lit `userinfo`, attribue le rôle choisi à l'inscription |

> **Choix retenu** : upload direct depuis l'UI vers Cloudinary avec une signature générée par le Backend ; le Backend garde l'accès à Cloudinary pour supprimer un média (créateur ou modération).

```mermaid
C4Container
  title Clic & Clap — Conteneurs
  Person(client, "Client")
  Person(createur, "Créateur")
  Person(admin, "Administrateur")
  System_Boundary(cc, "Clic & Clap") {
    Container(static, "Static content", "Folder Website (Vite)", "Build du frontend")
    Container(ui, "UI", "React", "Interface web")
    Container(api, "Backend", "Spring Boot — un seul .jar", "Monolithe modulaire")
    ContainerDb(db, "Database", "PostgreSQL", "Données de la plateforme")
  }
  System_Ext(cloudinary, "Stockage des photos", "Cloudinary")
  System_Ext(idp, "Fournisseur d'identité", "Zitadel (OIDC)")
  Rel(static, ui, "Fournit")
  Rel(client, ui, "Utilise")
  Rel(createur, ui, "Utilise")
  Rel(admin, ui, "Utilise")
  Rel(ui, api, "Requêtes REST", "JSON/HTTPS, CORS")
  Rel(api, db, "Lit et écrit dans", "JDBC / JdbcClient")
  Rel(ui, cloudinary, "Upload direct signé, affichage")
  Rel(api, cloudinary, "Signe les uploads, supprime les médias")
  Rel(ui, idp, "Connexion, inscription (OIDC + PKCE)")
  Rel(api, idp, "Vérifie les jetons, attribue le rôle")
```

> Capture IcePanel — un seul `.jar` backend, la base PostgreSQL, le frontend React et les systèmes SaaS.
>
> ![Niveau 2 — Conteneurs](niveau2-conteneurs.png)
>
> ⚠️ Depuis #5, cette capture ne montre plus le découpage réel en production (Static content hébergé séparément, pas de relation Backend → Static content). Elle montre aussi le service d'e-mails, retiré du périmètre (#178), et pas Zitadel. L'essai IcePanel étant terminé, elle ne peut plus être régénérée : le tableau et le bloc Mermaid ci-dessus font foi.

---

## Schéma physique de la base

Le contenu du conteneur **Database** (tables, colonnes, clés, contraintes et index) est décrit dans [schema-bd.md](schema-bd.md), en cohérence avec `backend/src/main/resources/schema.sql`.

---

## Niveau 3 — Modules du monolithe

Zoom sur la boîte **Backend** (`App: Spring Boot`), comme le niveau 3 « Publishing / Notifications » du cours. Chaque **module** est un composant (`Component: Spring Framework`). Une flèche entre modules est soit un **appel de l'API publique**, soit un **`publishEvent`** (libellé de flèche repris du cours).

### Modules

| Module | Responsabilités | API publique |
|--------|-----------------|--------------|
| users | Comptes locaux (créés depuis le jeton Zitadel), rôles (client / créateur / admin), sécurité de l'API, suspension et réactivation des comptes par l'admin (#174), refus des requêtes d'un compte suspendu (403 « Compte suspendu ») | `UserApi` |
| creators | Profil créateur (bio, ville, pays, zones, types de prestation), validation par l'admin, albums, photos et vidéos (Cloudinary) | `CreatorProfileService`, `AlbumService` |
| offerings | Prestations à prix fixe, options payantes, agenda (créneaux, préavis, marge) | `OfferingApi`, `AvailabilityApi` ; interfaces implémentées par `bookings` : `BookedPeriodsProvider`, `OfferingUsageChecker`, `SlotUsageChecker` |
| bookings | Réservation simple et pack, total et promo 5 % / 10 %, anti-collision, atomicité, statuts, annulation tardive, journal des statuts, expiration à 7 jours (`@Scheduled`) ; publie `BookingStatusChanged` | `BookingApi`, `BookingStatusChanged` |
| reputation | Avis et notes (30 jours, un par prestation), délai de réponse des créateurs, chiffres de l'accueil, badges Nouveau / Top créateur / Réponse rapide (#51, en revue) | `ReputationApi` |
| moderation | Signalements d'avis et de médias, traitement (suppression ou levée) | `ModerationApi` |
| catalog | Galerie publique, filtres, profil public d'un créateur, statistiques de la page d'accueil, catégories de prestation | `CategoryService` (utilisé par `admin`) |
| admin | Back-office : validation des créateurs, signalements, catégories, suspension des comptes, statistiques | — (n'est appelé par personne) |

### Relations entre modules

Relations relevées dans les imports du code (décembre 2026). Tous les modules qui exposent des routes authentifiées dépendent aussi de `users` pour identifier l'utilisateur (`UserApi.requireCurrentUserId`).

| De | Vers | Libellé |
|----|------|---------|
| UI | chaque module | Requêtes REST vers ses contrôleurs |
| chaque module (sauf `users`) | users | Identifie l'utilisateur connecté |
| creators | Stockage des photos | Signe les uploads, supprime les médias |
| offerings | creators | Vérifie que le créateur est validé et actif |
| bookings | offerings | Vérifie la disponibilité, récupère prix et options ; fournit les périodes réservées et bloque la suppression d'une prestation ou d'un créneau réservé |
| bookings | creators | Récupère le nom affiché des créateurs dans les réservations du client |
| reputation | bookings | Écoute `BookingStatusChanged` : prestations terminées (avis), demandes et réponses des créateurs (délai de réponse) |
| moderation | reputation | Supprime un avis signalé |
| moderation | creators | Supprime un média signalé |
| catalog | creators | Lit les profils actifs et les albums |
| catalog | offerings | Lit les prestations |
| catalog | reputation | Lit les avis, la note moyenne et les chiffres de l'accueil |
| catalog | users | Exclut les créateurs suspendus |
| admin | creators | Valide ou refuse les profils créateurs |
| admin | moderation | Traite les signalements |
| admin | catalog | Gère les catégories (`CategoryService`) |
| admin | bookings | Compte les réservations par statut (statistiques) |
| admin | users | Compte les utilisateurs par rôle (statistiques) ; liste, suspend et réactive les comptes (#174) |
| chaque module | Database | Lit et écrit dans (`JdbcClient`) |

> Le graphe de dépendances est **sans cycle** (vérifié par `ModularityTests`) : `users` ← `creators` ← `offerings` ← `bookings` ← `reputation` ← `moderation`, avec `admin` tout en haut. `catalog` dépend de `users`, `creators`, `offerings` et `reputation` ; seul `admin` dépend de `catalog` (gestion des catégories, #50). `bookings` ne connaît pas `reputation` : il publie `BookingStatusChanged` sans savoir qui l'écoute.

> **3a — Modules du monolithe** : les modules et leurs dépendances (appels d'API publique et `publishEvent`).
>
> ![Niveau 3 — Modules](niveau3-modules.png)
>
> ⚠️ Captures d'octobre 2026 (3a à 3d) : elles montrent encore le module `notifications` et ses événements, retirés en v1.0 (#178), et pas les relations ajoutées depuis (suspension, statistiques, délai de réponse). Les tableaux ci-dessus font foi.
>
> **3b — Réservation** : flux de vie d'une réservation, de la demande à la confirmation, au refus ou à l'expiration automatique.
>
> ![Niveau 3 — Réservation](niveau3-reservation.png)
>
> **3c — Consultation et réputation** : `catalog` agrège les données publiques ; `reputation` calcule les avis, les chiffres de l'accueil et les badges.
>
> ![Niveau 3 — Consultation et réputation](niveau3-consultation-reputation.png)
>
> **3d — Administration et modération** : validation des créateurs, traitement des signalements, gestion des catégories.
>
> ![Niveau 3 — Administration et modération](niveau3-administration-moderation.png)

---

## Niveau 4 — Code du module `bookings` (facultatif)

Le cours présente le niveau 4 comme un diagramme de classes UML, généré depuis l'IDE (IntelliJ) une fois le code écrit. On ne le fait que pour le module le plus riche. Voici ses classes réelles (`be.heh.clipclap.bookings`), regroupées comme dans l'exemple PubNotify en couches.

| Group | Composant | Rôle |
|-------|-----------|------|
| Controller | `BookingController` | Créer (simple ou pack), annuler, confirmer, refuser, marquer terminée, lister, détail |
| Service | `BookingServiceImpl` | Statuts et transitions, anti-collision, atomicité du pack, total et promo (`PackDiscount`), annulation tardive, journal des statuts ; publie `BookingStatusChanged` |
| Scheduler | `BookingExpirationScheduler` | Toutes les heures : passe en « Expirée » les demandes sans réponse depuis 7 jours ou dont le créneau a commencé, ce qui libère le créneau |
| Repository | `BookingRepository` | Réservations, packs et journal des changements de statut (`booking_status_history`) |
| API (racine du module) | `BookingApi` (`BookingApiImpl`) | Comptage des réservations par statut pour les statistiques d'`admin` (#52) |
| API (racine du module) | `BookingStatusChanged` | Événement publié à chaque changement de statut (record), écouté par `reputation` |
| Implémentations pour `offerings` | `BookingPeriodsProvider`, `BookingUsageChecker`, `BookingSlotUsageChecker` | Périodes réservées (agenda et marge), blocage de la suppression d'une prestation ou d'un créneau réservé |

| De | Vers | Libellé |
|----|------|---------|
| UI | `BookingController` | Requêtes pour réserver et suivre |
| `BookingController` | `BookingServiceImpl` | Délègue la logique métier |
| `BookingExpirationScheduler` | `BookingServiceImpl` | Expire les demandes en retard |
| `BookingServiceImpl` | `AvailabilityApi`, `OfferingApi` (module offerings) | Vérifie le créneau, récupère le prix et les options |
| `BookingServiceImpl` | module reputation | `publishEvent` (`BookingStatusChanged`) |
| `BookingServiceImpl` | `BookingRepository` | Lit et écrit les réservations et le journal des statuts |
| `BookingRepository` | Database | Lit et écrit dans |

---

## Déploiement (hors C4 du cours — complément)

Sur le modèle du diagramme « Developer laptop » de PubNotify. En local, la base est lancée automatiquement par `spring-boot-docker-compose` (dépendance `developmentOnly`) à partir du `compose.yaml` à la racine du projet.

### Environnement local (développement)

| Group (environnement) | Contient | Détail |
|-----------------------|----------|--------|
| Developer laptop → OS du poste | tout ce qui suit | Windows 11 pour Francisco ; tout OS faisant tourner Java 17, Node 22 et Docker |
| Serveur web — `Group: Vite.js` | Static content | `npm run dev` — Node.js 22.13.1 |
| Navigateur web — `Group: Chrome` | UI | React exécuté dans le navigateur |
| Java Virtual Machine — `Group: Java` | Backend | le `.jar` Spring Boot (Gradle) — Java 17 (toolchain Gradle) |
| Docker (`compose.yaml`) | Database | image `postgres:17-alpine` (aussi utilisée par les tests via Testcontainers) — Docker 29.8.0 |
| (hors laptop) | Stockage des photos (Cloudinary), fournisseur d'identité (Zitadel) | services SaaS |

> Capture IcePanel — environnement local : Spring Boot, Docker (PostgreSQL), Vite, sur le poste du développeur.
>
> ![Déploiement local](deploiement-local.png)

### Environnement en ligne (production)

| Group | Contient |
|-------|----------|
| Render — conteneur Docker (`backend/Dockerfile`, cf. #5) | Backend (un seul `.jar`, API seule) |
| Neon | PostgreSQL managé (Database) ; la base gratuite de Render ayant expiré, la base de production est passée chez Neon |
| Vercel | Static content (build React déployé seul, previews automatiques par PR) |
| (SaaS) | Stockage des photos (Cloudinary), fournisseur d'identité (Zitadel) |

La configuration de la base (URL, identifiants) est renseignée dans les variables d'environnement du service Render, géré par Gedeon ; aucune valeur n'est versionnée.

-------|----------|
| Render — conteneur Docker (`backend/Dockerfile`, cf. #5) | Backend (un seul `.jar`) |
| Render | PostgreSQL managé (Database) |
| Vercel | Static content (build React déployé seul, previews automatiques par PR) |

---

## Journal des modifications

| Date | Version | Modification | Raison |
|------|---------|--------------|--------|
| 2026-12-25 | v1.9 | Module `notifications` retiré (resté vide) et service d'e-mails retiré du périmètre ; Zitadel comme fournisseur d'identité (niveaux 1 et 2) ; tableaux du niveau 3 et classes du niveau 4 réécrits d'après le code ; événement unique `BookingStatusChanged` ; production : base sur Neon ; captures IcePanel signalées comme dépassées | Documentation finale de la v1.0 alignée sur le code (audit du 25/12, #178) |
| 2026-11-16 | v1.8 | Retour à un Static content hébergé séparément (Vercel), le Backend (Render) redevenant une API seule : relation Backend → Static content retirée (tableau, Mermaid), environnement de production mis à jour | Demande de l'enseignant (deux origines distinctes, reliées par CORS) ; remplace la décision du 11/11 (#60) |
| 2026-11-11 | v1.7 | Static content servi par le Backend en production : build React embarqué dans le `.jar`, un seul conteneur Docker ; tableau, relations, Mermaid et environnement de production mis à jour (le PNG du niveau 2 ne peut plus être régénéré) | Render Service Previews ne crée qu'un aperçu par service : un seul service montre l'API et le frontend ensemble (issue #60) |
| 2026-10-16 | v1.6 | Ajout du schéma physique de la base de données ([schema-bd.md](schema-bd.md)) | Exigé par la consigne (section 7), issue #26 |
| 2026-10-12 | v1.5 | Package racine `be.heh.clipclap` et classe `ClipclapApplication`, Java 17, image `postgres:17-alpine` | Alignement sur le code réel après la décision du binôme (issue #24) |
| 2026-10-12 | v1.4 | Ajout des 7 captures PNG IcePanel dans `docs/architecture/` ; niveau 3 découpé en 4 vues (Modules, Réservation, Consultation-réputation, Administration-modération) ; chemins d'images corrigés | L'essai IcePanel se termine ; les PNG font référence permanente |
| 2026-10-05 | v1.3 | Ajout du module **`catalog`** (lecture seule : galerie, filtres, profil public, stats d'accueil) ; ajout de la relation `notifications → users` ; versions déploiement renseignées (Temurin 25, Node 22, Docker 29, postgres:18) | Supprime le cycle `creators ↔ offerings` et isole l'assemblage de données publiques dans un module dédié |
| 2026-09-21 | v1.2 | Ajout du diagramme déploiement, choix upload signé Cloudinary, module `notifications` en statut Future | Aligner avec les décisions d'architecture prises en séance |