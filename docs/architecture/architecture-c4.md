# Architecture — monolithe modulaire et modèle C4 (IcePanel)

Projet **Clic & Clap** — Derouck Arredondo Francisco Homero · Dassi Kouam Gedeon
Version 1.4 — Octobre 2026

## Choix d'architecture

Clic & Clap est un **monolithe modulaire** : un seul projet Spring Boot, compilé en un seul `.jar`, déployé comme un seul processus et connecté à une seule base PostgreSQL. Le code est découpé par **domaine métier** (modules `users`, `creators`, `offerings`, `bookings`, `reputation`, `moderation`, `catalog`, `admin`, `notifications`).

Conventions **Spring Modulith** (cours, chapitre 5) :

- chaque module est un **sous-package direct** du package principal (ex. `be.heh.clipclap.bookings`) ;
- les types placés **à la racine** du module forment son API (façade `BookingApi`, records, événements comme `BookingConfirmed`) ;
- tout le reste (contrôleur, service, repository `JdbcClient`) va dans le sous-package **`internal`** et reste invisible pour les autres modules ;
- les dépendances entre modules forment un **graphe sans cycle** ;
- les modules communiquent **de préférence par événements** (`ApplicationEventPublisher.publishEvent` + `@ApplicationModuleListener`), et par appel direct de l'API publique seulement quand une réponse immédiate est nécessaire (ex. vérifier qu'un créneau est libre) ;
- la structure est vérifiée par un test `ApplicationModules.of(ClipclapApplication.class).verify()` (cycles + visibilité).

Les diagrammes officiels sont réalisés dans **IcePanel** (outil imposé), en reprenant les conventions de l'exemple **PubNotify** fourni par l'enseignant. Ce document sert de référence pour les saisir ; les blocs Mermaid ne sont qu'un aperçu lisible sur GitHub.

**Diagrammes IcePanel** : [https://s.icepanel.io/LhJJxAELCMfdkx/YeYM](https://s.icepanel.io/LhJJxAELCMfdkx/YeYM)
Fichier d'import et instructions : [docs/icepanel/README.md](../icepanel/README.md).

> L'essai IcePanel se termine prochainement ; les captures PNG dans `docs/architecture/` font foi comme référence permanente.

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
- **Statut IcePanel** : `Live` pour ce qui est prévu dans le cahier des charges, `Future` (petit cercle violet pointillé dans l'exemple) pour ce qui n'est pas encore validé — ici le service d'e-mails et le fournisseur d'identité, avec leurs flèches.
- Composants du niveau 3 : technologie `Component: Spring Framework`, conteneur Backend `App: Spring Boot`.
- Les systèmes externes indiquent leur technologie : `External system: <techno>`.
- Les Apps et Stores indiquent leur technologie : `App: React`, `Store: PostgreSQL`.
- Les flèches portent un verbe court en français.

> Les points marqués **(à confirmer)** ne sont pas encore décidés dans le cahier des charges.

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
| Service d'envoi d'e-mails | External system | `External system: Brevo` — statut **Future** **(à confirmer)** |
| Fournisseur d'identité | External system | `External system: Google (OAuth2)` — statut **Future** **(Bonus, à confirmer avec l'enseignant)** |

### Relations

| De | Vers | Libellé |
|----|------|---------|
| Visiteur | Clic & Clap | Parcourt, consulte les profils, s'inscrit |
| Client | Clic & Clap | Réserve, annule, laisse un avis, signale |
| Créateur | Clic & Clap | Gère son profil, son agenda et ses réservations |
| Administrateur | Clic & Clap | Valide, modère, gère les catégories |
| Clic & Clap | Stockage des photos | Stocke et diffuse les photos des portfolios |
| Clic & Clap | Service d'envoi d'e-mails | Envoie les notifications de réservation |
| Service d'envoi d'e-mails | Créateur | Notifie une nouvelle demande |
| Service d'envoi d'e-mails | Client | Notifie la confirmation, le refus ou l'expiration |
| Clic & Clap | Fournisseur d'identité | Authentifie l'utilisateur **(si OAuth2 validé)** |

```mermaid
C4Context
  title Clic & Clap — Contexte
  Person(visiteur, "Visiteur", "Parcourt la galerie et consulte les profils")
  Person(client, "Client", "Réserve, suit ses réservations, laisse des avis")
  Person(createur, "Créateur", "Portfolio, prestations, agenda, réservations")
  Person(admin, "Administrateur", "Valide, modère, gère les catégories")
  System(cc, "Clic & Clap", "Plateforme de réservation de créateurs visuels")
  System_Ext(cloudinary, "Stockage des photos", "Cloudinary")
  System_Ext(mail, "Service d'envoi d'e-mails", "Brevo (Future)")
  Rel(visiteur, cc, "Parcourt, consulte, s'inscrit")
  Rel(client, cc, "Réserve, annule, laisse un avis")
  Rel(createur, cc, "Gère profil, agenda, réservations")
  Rel(admin, cc, "Valide, modère")
  Rel(cc, cloudinary, "Stocke et diffuse les photos")
  Rel(cc, mail, "Envoie les notifications")
  Rel(mail, createur, "Notifie une nouvelle demande")
  Rel(mail, client, "Notifie confirmation / refus")
```

> Capture IcePanel — vue d'ensemble : acteurs, système Clic & Clap et systèmes externes (Cloudinary, Brevo, Google).
>
> ![Niveau 1 — Contexte](niveau1-contexte.png)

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
| Backend | Service d'envoi d'e-mails | Envoie les notifications (statut Future) |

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
  System_Ext(mail, "Service d'envoi d'e-mails", "Brevo (Future)")
  Rel(static, ui, "Fournit")
  Rel(client, ui, "Utilise")
  Rel(createur, ui, "Utilise")
  Rel(admin, ui, "Utilise")
  Rel(ui, api, "Requêtes REST", "JSON/HTTPS, CORS")
  Rel(api, db, "Lit et écrit dans", "JDBC / JdbcClient")
  Rel(ui, cloudinary, "Upload direct signé, affichage")
  Rel(api, cloudinary, "Signe les uploads, supprime les médias")
  Rel(api, mail, "Envoie les notifications")
```

> Capture IcePanel — un seul `.jar` backend, la base PostgreSQL, le frontend React et les systèmes SaaS.
>
> ![Niveau 2 — Conteneurs](niveau2-conteneurs.png)
>
> ⚠️ Depuis #5, cette capture ne montre plus le découpage réel en production (Static content hébergé séparément, pas de relation Backend → Static content). L'essai IcePanel étant terminé, elle ne peut plus être régénérée : le tableau et le bloc Mermaid ci-dessus font foi.

---

## Schéma physique de la base

Le contenu du conteneur **Database** (tables, colonnes, clés, contraintes et index) est décrit dans [schema-bd.md](schema-bd.md), en cohérence avec `backend/src/main/resources/schema.sql`.

---

## Niveau 3 — Modules du monolithe

Zoom sur la boîte **Backend** (`App: Spring Boot`), comme le niveau 3 « Publishing / Notifications » du cours. Chaque **module** est un composant (`Component: Spring Framework`). Une flèche entre modules est soit un **appel de l'API publique**, soit un **`publishEvent`** (libellé de flèche repris du cours).

### Modules

| Module | Responsabilités | API publique |
|--------|-----------------|--------------|
| users | Inscription, connexion, rôles (client / créateur / admin), suspension | `UserApi` |
| creators | Profil créateur (bio, ville, pays, zones, spécialités), validation, albums et photos, galerie publique et filtres | `CreatorApi` |
| offerings | Catégories de prestation, prestations à prix fixe, options payantes, agenda (créneaux, préavis, marge) | `OfferingApi` |
| bookings | Réservation simple et pack, total et promo 5 % / 10 %, anti-collision, atomicité, statuts, annulation tardive, journal des statuts, expiration à 7 jours (`@Scheduled`) | `BookingApi` |
| reputation | Avis et notes (30 jours, un par prestation), badges Nouveau / Top créateur / Réponse rapide | `ReputationApi` |
| moderation | Signalements d'avis et de médias, traitement (suppression ou levée) | `ModerationApi` |
| catalog | Galerie publique, filtres, profil public d'un créateur, statistiques de la page d'accueil — module lecture seule qui agrège `creators`, `offerings` et `reputation` | — (n'expose rien vers les autres modules ; personne ne dépend de lui) |
| admin | Back-office : validation des créateurs, catégories, suspension, statistiques | — (n'est appelé par personne) |
| notifications | Écoute les événements de réservation et envoie les e-mails **(Future)** | — (n'expose rien : il écoute seulement) |

### Relations entre modules

| De | Vers | Libellé |
|----|------|---------|
| UI | chaque module | Requêtes REST vers ses contrôleurs |
| creators | users | Vérifie le compte et le rôle |
| creators | Stockage des photos | Signe les uploads, supprime les médias |
| offerings | creators | Vérifie que le créateur est validé et actif |
| bookings | offerings | Vérifie la disponibilité, récupère prix et options |
| bookings | users | Vérifie le client (pas de réservation de ses propres prestations) |
| bookings | notifications | `publishEvent` : `BookingRequested`, `BookingConfirmed`, `BookingRefused`, `BookingExpired` |
| catalog | creators | Lit les profils actifs et les albums |
| catalog | offerings | Lit les prestations et catégories |
| catalog | reputation | Lit les avis et la note moyenne ; chiffres de l'accueil (prestations terminées, note moyenne, délai de réponse) |
| reputation | bookings | Écoute `BookingStatusChanged` : prestations terminées (avis), demandes et réponses des créateurs (délai de réponse) |
| moderation | reputation | Supprime un avis signalé |
| moderation | creators | Supprime un média signalé |
| admin | users / creators / offerings / bookings / moderation / catalog | Valide, suspend, gère les catégories (`CategoryService` de `catalog`), consulte les statistiques |
| notifications | users | Récupère l'adresse e-mail du destinataire |
| notifications | Service d'envoi d'e-mails | Envoie un e-mail |
| chaque module | Database | Lit et écrit dans (`JdbcClient`) |

> Le graphe de dépendances est **sans cycle** : `users` ← `creators` ← `offerings` ← `bookings` ← `reputation` ← `moderation`, avec `admin` tout en haut. `catalog` dépend de `creators`, `offerings`, `reputation` et `bookings` ; seul `admin` dépend de `catalog` (gestion des catégories, #50). `notifications` dépend de `bookings` (il écoute ses événements) et de `users` (pour l'e-mail) ; `bookings` ne connaît pas `notifications`.

> **3a — Modules du monolithe** : les 9 modules et leurs dépendances (appels d'API publique et `publishEvent`).
>
> ![Niveau 3 — Modules](niveau3-modules.png)
>
> **3b — Réservation** : flux de vie d'une réservation, de la demande à la confirmation, au refus ou à l'expiration automatique.
>
> ![Niveau 3 — Réservation](niveau3-reservation.png)
>
> **3c — Consultation et réputation** : `catalog` agrège les données publiques ; `reputation` calcule les badges.
>
> ![Niveau 3 — Consultation et réputation](niveau3-consultation-reputation.png)
>
> **3d — Administration et modération** : validation des créateurs, traitement des signalements, gestion des catégories.
>
> ![Niveau 3 — Administration et modération](niveau3-administration-moderation.png)

---

## Niveau 4 — Code du module `bookings` (facultatif)

Le cours présente le niveau 4 comme un diagramme de classes UML, généré depuis l'IDE (IntelliJ) une fois le code écrit. On ne le fait que pour le module le plus riche. En attendant, voici les classes prévues ; dans IcePanel, on peut les montrer en Groups `Controller` / `Service` / `Repository` comme dans l'exemple PubNotify en couches.

| Group | Composant | Rôle |
|-------|-----------|------|
| Controller | BookingController | Créer (simple ou pack), annuler, confirmer, refuser, marquer terminée, lister |
| Service | BookingService | Statuts, anti-collision, atomicité du pack, promo, annulation tardive |
| API (racine du module) | BookingApi | Porte d'entrée publique : comptage des réservations par statut pour les statistiques d'`admin` (#52). `reputation` passe par l'événement `BookingStatusChanged` |
| API (racine du module) | BookingConfirmed, BookingRequested… | Événements publiés (records) |
| Scheduler | ExpirationScheduler | Passe en « Expirée » les demandes sans réponse depuis 7 jours et libère le créneau |
| Repository | JdbcBookingRepository | Réservations et lignes de pack |
| Repository | JdbcStatusHistoryRepository | Journal des changements de statut |

| De | Vers | Libellé |
|----|------|---------|
| UI | BookingController | Requêtes pour réserver et suivre |
| BookingController | BookingService | Délègue la logique métier |
| ExpirationScheduler | BookingService | Expire les demandes de plus de 7 jours |
| BookingService | OfferingApi (module offerings) | Vérifie le créneau, récupère le prix |
| BookingService | module notifications | `publishEvent` (BookingConfirmed…) |
| BookingService | JdbcBookingRepository | Lit et écrit les réservations |
| BookingService | JdbcStatusHistoryRepository | Journalise le changement de statut |
| Repositories | Database | Lit et écrit dans |

> Les noms de classes sont une **proposition** à aligner sur le code réel.

---

## Déploiement (hors C4 du cours — complément)

Sur le modèle du diagramme « Developer laptop » de PubNotify. En local, la base est lancée automatiquement par `spring-boot-docker-compose` (dépendance `developmentOnly`) à partir du `compose.yaml` à la racine du projet.

### Environnement local (développement)

| Group (environnement) | Contient | Détail |
|-----------------------|----------|--------|
| Developer laptop → OS du poste | tout ce qui suit | Windows 11 (Francisco) — OS Gedeon à confirmer |
| Serveur web — `Group: Vite.js` | Static content | `npm run dev` — Node.js 22.13.1 |
| Navigateur web — `Group: Chrome` | UI | React exécuté dans le navigateur |
| Java Virtual Machine — `Group: Java` | Backend | le `.jar` Spring Boot (Gradle) — Java 17 (toolchain Gradle) |
| Docker (`compose.yaml`) | Database | image `postgres:17-alpine` (aussi utilisée par les tests via Testcontainers) — Docker 29.8.0 |
| (hors laptop) | Stockage des photos, Service d'envoi d'e-mails | services SaaS |

> Capture IcePanel — environnement local : Spring Boot, Docker (PostgreSQL), Vite, sur le poste du développeur.
>
> ![Déploiement local](deploiement-local.png)

### Environnement en ligne (production) — (à confirmer)

| Group | Contient |
|-------|----------|
| Render — conteneur Docker (`backend/Dockerfile`, cf. #5) | Backend (un seul `.jar`) |
| Render | PostgreSQL managé (Database) |
| Vercel | Static content (build React déployé seul, previews automatiques par PR) |

---

## Journal des modifications

| Date | Version | Modification | Raison |
|------|---------|--------------|--------|
| 2026-11-16 | v1.8 | Retour à un Static content hébergé séparément (Vercel), le Backend (Render) redevenant une API seule : relation Backend → Static content retirée (tableau, Mermaid), environnement de production mis à jour | Demande de l'enseignant (deux origines distinctes, reliées par CORS) ; remplace la décision du 11/11 (#60) |
| 2026-11-11 | v1.7 | Static content servi par le Backend en production : build React embarqué dans le `.jar`, un seul conteneur Docker ; tableau, relations, Mermaid et environnement de production mis à jour (le PNG du niveau 2 ne peut plus être régénéré) | Render Service Previews ne crée qu'un aperçu par service : un seul service montre l'API et le frontend ensemble (issue #60) |
| 2026-10-16 | v1.6 | Ajout du schéma physique de la base de données ([schema-bd.md](schema-bd.md)) | Exigé par la consigne (section 7), issue #26 |
| 2026-10-12 | v1.5 | Package racine `be.heh.clipclap` et classe `ClipclapApplication`, Java 17, image `postgres:17-alpine` | Alignement sur le code réel après la décision du binôme (issue #24) |
| 2026-10-12 | v1.4 | Ajout des 7 captures PNG IcePanel dans `docs/architecture/` ; niveau 3 découpé en 4 vues (Modules, Réservation, Consultation-réputation, Administration-modération) ; chemins d'images corrigés | L'essai IcePanel se termine ; les PNG font référence permanente |
| 2026-10-05 | v1.3 | Ajout du module **`catalog`** (lecture seule : galerie, filtres, profil public, stats d'accueil) ; ajout de la relation `notifications → users` ; versions déploiement renseignées (Temurin 25, Node 22, Docker 29, postgres:18) | Supprime le cycle `creators ↔ offerings` et isole l'assemblage de données publiques dans un module dédié |
| 2026-09-21 | v1.2 | Ajout du diagramme déploiement, choix upload signé Cloudinary, module `notifications` en statut Future | Aligner avec les décisions d'architecture prises en séance |