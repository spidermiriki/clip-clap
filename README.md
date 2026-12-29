# Clic & Clap

Plateforme web de mise en relation entre créateurs visuels (photographes et vidéastes) et clients souhaitant réserver une prestation.

## Binôme

| Nom | Modules dont il est responsable |
|-----|--------------------------------|
| Derouck Arredondo Francisco Homero | `creators`, `offerings`, `catalog`, `admin` (profil, albums, prestations, agenda, galerie, back-office) |
| Dassi Kouam Gedeon | `users`, `bookings`, `reputation`, `moderation` (authentification, réservations, avis, signalements) |

> Chaque module a un seul responsable ; l'autre membre relit ses pull requests. Détail dans le [plan de release](docs/plan-de-release.md#répartition-des-responsabilités).

## Stack technique

| Couche | Technologie |
|--------|-------------|
| Architecture | Monolithe modulaire (Spring Modulith) |
| Backend | Spring Boot 4, contrôleurs REST |
| Authentification | Zitadel (OIDC) + Spring Security |
| Persistance | Spring JDBC (`JdbcClient`) + PostgreSQL |
| Frontend | React (Vite) |
| Stockage médias | Cloudinary |
| Tests | JUnit, Mockito, RestTestClient, Spring Modulith, Testcontainers |
| Conteneurisation | Docker (application + base de données) |
| Build | Gradle |
| Java | 17+ |
| Diagrammes d'architecture | IcePanel (modèle C4) |

## Rôles utilisateurs

- **Visiteur** — navigation publique, galerie filtrée, profils créateurs, inscription
- **Créateur** — gestion du profil, albums et photos, prestations à prix fixe, agenda, traitement des réservations reçues
- **Client** — réservation de prestations (simple ou en pack), suivi et annulation, avis et notes, signalements
- **Administrateur** — validation des comptes créateurs, modération des signalements, gestion des catégories, suspension des comptes

> Les fonctionnalités bonus (favoris, vidéos par lien, recherche avancée) ne seront développées que si le temps le permet. Voir le [plan de release](docs/plan-de-release.md).

## Documentation

- [Fonctionnalités détaillées](docs/fonctionnalites.md)
- [Plan de release](docs/plan-de-release.md)
- [Architecture C4](docs/architecture/architecture-c4.md)
- [Schéma de la base de données](docs/architecture/schema-bd.md)
- [Wireframes](docs/wireframes.md)
- [Plan de tests](docs/tests.md)
- [Journal des problèmes rencontrés](docs/journal-problemes.md)

## Architecture

Clic & Clap est un **monolithe modulaire** : un seul `.jar` Spring Boot, divisé en 8 modules métier (`users`, `creators`, `offerings`, `bookings`, `reputation`, `moderation`, `catalog`, `admin`).

Conventions clés :
- Les données sont accédées via **`JdbcClient`** (pas de Spring Data JPA).
- Chaque module expose son API à la racine du package ; tout le reste est dans `internal` et reste invisible pour les autres modules.
- Les modules s'appellent par leur **API publique** quand une réponse immédiate est nécessaire. Un seul événement circule : `BookingStatusChanged`, publié par `bookings` (`publishEvent`) et écouté par `reputation` avec `@TransactionalEventListener` dans sa propre transaction (le module d'événements de Spring Modulith n'est pas utilisé).
- La structure est vérifiée automatiquement par `ApplicationModules.of(ClipclapApplication.class).verify()` (test `ModularityTests`).
- Une **tâche planifiée** (`@Scheduled`, toutes les heures) expire les demandes de réservation restées En attente 7 jours ou dont le créneau a commencé (#36).
- `reputation` écoute l'événement `BookingStatusChanged` de `bookings` après le commit (`@TransactionalEventListener`, dans sa propre transaction) : passage à Terminée pour ouvrir l'avis (#45), demandes et réponses des créateurs pour le délai moyen de réponse (#163). Le module d'événements de Spring Modulith n'est pas inclus, d'où ce choix plutôt que `@ApplicationModuleListener`.

Diagrammes C4 complets : [docs/architecture/architecture-c4.md](docs/architecture/architecture-c4.md)

## Installation et lancement

### Prérequis

| Outil | Version | Utilisation |
|-------|---------|-------------|
| Java (JDK) | 17 | Backend Spring Boot |
| Node.js | 22 ou plus récent | Frontend React (Vite) |
| Docker Desktop | lancé avant de démarrer le backend ou les tests | Base PostgreSQL locale et tests |
| Git | — | Récupération du code |

Gradle n'est pas à installer : le wrapper `gradlew` du dépôt le télécharge automatiquement.

### Récupérer le projet

```bash
git clone https://github.com/spidermiriki/clip-clap.git
cd clip-clap
```

### Lancer le backend

```bash
cd backend
./gradlew bootRun        # Windows (PowerShell) : .\gradlew.bat bootRun
```

- Spring Boot démarre **automatiquement** la base PostgreSQL décrite dans `compose.yaml`, à la racine du dépôt (Docker doit être lancé). Les tables sont créées au démarrage par `schema.sql`.
- L'API répond sur http://localhost:8080.
- La documentation de l'API (Swagger UI) est disponible sur http://localhost:8080/swagger-ui.html.

### Lancer le frontend

Dans un second terminal :

```bash
cd frontend
npm install              # uniquement la première fois, ou après un changement de package.json
npm run dev
```

- L'application s'ouvre sur http://localhost:5173. **Ce port est obligatoire pour la connexion** : c'est la seule adresse de retour autorisée dans Zitadel. Si Vite annonce un autre port, libérez le 5173 ou lancez `npm run dev -- --port 5173 --strictPort`.
- Les appels à `/api` sont redirigés vers le backend sur le port 8080 (`frontend/vite.config.js`).

### Données de démonstration

Le profil Spring `demo` ajoute des créateurs fictifs (`backend/src/main/resources/demo-data.sql`) : 10 créateurs visibles en Belgique et en France, avec leurs types de prestation et des albums (dont une vidéo, pour le filtre « Vidéo »), plus un compte suspendu et un profil en attente qui n'apparaissent pas dans la galerie. Deux d'entre eux (Farid Benali et Alice Martin) ont des prestations avec options et des créneaux libres sur les trois semaines à venir, pour tester la réservation (#141). Le script est rejouable à chaque démarrage.

```bash
cd backend
./gradlew bootRun --args='--spring.profiles.active=demo'   # PowerShell : .\gradlew.bat bootRun --args='--spring.profiles.active=demo'
```

- Avec la stack Docker locale (`docker compose --profile app up`, qui ne lance que l'API et la base ; le frontend se lance avec `npm run dev`), le profil `demo` est **actif par défaut** ; `SPRING_PROFILES_ACTIVE=default` dans `.env` le désactive.
- Ces comptes (`...@clicclap.test`) n'existent pas dans Zitadel : on ne peut pas s'y connecter.
- Les tests ne chargent jamais ces données, sauf `DemoDataIT`, qui les vérifie sur sa propre base.
- Quatre créateurs ont un album de départ de deux photos, servies par la médiathèque Cloudinary du projet (aucun identifiant n'est nécessaire pour les afficher).

### Exécuter les tests

```bash
cd backend
./gradlew test           # Windows (PowerShell) : .\gradlew.bat test
```

Docker doit être lancé : les tests démarrent leur propre base PostgreSQL jetable avec Testcontainers, indépendante de la base locale. Le rapport est généré dans `backend/build/reports/tests/test/index.html`.

Pour vérifier le build du frontend :

```bash
cd frontend
npm run build
```

### Configuration

Aucun fichier de configuration n'est nécessaire en local : les valeurs par défaut pointent vers la base de `compose.yaml` et vers l'instance Zitadel du projet.

**Authentification (Zitadel).** La connexion et l'inscription sont déléguées à Zitadel (flux OIDC avec PKCE, aucun mot de passe stocké dans Clic & Clap). Le backend vérifie la signature et l'audience de chaque token ; le compte local est créé à la première connexion. Ces valeurs ne sont pas secrètes et peuvent être remplacées :

| Variable | Utilisée par | Valeur par défaut |
|----------|--------------|-------------------|
| `ZITADEL_ISSUER` | backend | `https://clic-clap-jiufbb.eu1.zitadel.cloud` |
| `ZITADEL_PROJECT_ID` | backend (audience attendue) | ID du projet « Clic & Clap » |
| `VITE_ZITADEL_ISSUER`, `VITE_ZITADEL_CLIENT_ID`, `VITE_ZITADEL_PROJECT_ID` | frontend, dans `frontend/.env.local` (modèle : `frontend/.env.example`) | instance, application `clicclap-web` et projet « Clic & Clap » |

Pour se connecter en local, utiliser un compte de test de l'instance Zitadel (créés dans la console Zitadel, rôles `CLIENT` et `CREATOR`). Les mots de passe ne sont jamais écrits dans le dépôt.

**Attribution des rôles (issue #11).** Le choix client / créateur à l'inscription attribue le rôle dans Zitadel via l'API de gestion, avec un compte de service. Ces valeurs **sont secrètes** et ne doivent jamais être commitées :

| Variable | Utilisée par | Rôle |
|----------|--------------|------|
| `ZITADEL_SERVICE_TOKEN` | backend | Jeton (PAT) d'un compte de service Zitadel avec la permission `user.grant.write` |
| `ZITADEL_ORG_ID` | backend | Identifiant de l'organisation Zitadel (console Zitadel > Organisation > Détails) |

Sans ces deux variables, l'application démarre normalement ; seul `POST /api/users/me/role` échoue tant qu'elles ne sont pas renseignées.

Les identifiants **Cloudinary** (upload des photos, #15) sont lus depuis `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY` et `CLOUDINARY_API_SECRET` (console Cloudinary > Dashboard). Sans eux, l'application démarre normalement ; seul l'envoi de photos répond 503.

- Avec la stack Docker locale (`docker compose --profile app up`, qui ne lance que l'API et la base ; le frontend se lance avec `npm run dev`), ils sont lus dans le fichier `.env` à la racine.
- Avec `./gradlew bootRun`, Spring ne lit pas `.env` : exportez les trois variables dans le terminal avant de lancer le backend.
- Le secret ne quitte jamais le backend : le navigateur ne reçoit qu'une signature, valable pour le dossier de l'album.
- Les tests n'appellent jamais Cloudinary (identifiants factices, signature calculée localement).

Les vrais secrets sont lus depuis des variables d'environnement (fichier `.env`, voir `.env.example`) et **ne doivent jamais être commités**.

### Problèmes fréquents

- **Erreur Docker au démarrage du backend ou des tests** (`docker compose` ou Testcontainers ne trouve pas Docker) : Docker Desktop n'est pas lancé, ou pas encore prêt.
- **Erreur de redirection sur la page Zitadel** (« redirect_uri invalide ») : le frontend ne tourne pas sur le port 5173.
- **`Port 8080 was already in use`** : un autre programme utilise ce port. Arrêtez-le, ou lancez le backend sur un autre port avec `./gradlew bootRun --args=--server.port=8081`. Le proxy `/api` du frontend vise toutefois le port 8080.
- **Erreur CORS dans la console** (« blocked by CORS policy ») : l'origine du site est absente de `CORS_ALLOWED_ORIGIN_PATTERNS` sur Render. Vérifier l'adresse exacte, en `https`, **sans slash final** (`https://clip-clap-gamma.vercel.app`, pas `https://clip-clap-gamma.vercel.app/`), puis redémarrer le service.
- **La galerie ne charge pas en production** : dans l'onglet Réseau des outils de développement, vérifier que la requête part vers l'API Render (`clip-clap-l93o.onrender.com`) et pas vers Vercel. Sinon, vérifier sur Vercel que la variable s'appelle bien `VITE_API_BASE_URL`, puis **redéployer** le site : Vite fige les `VITE_*` au moment du build (voir le journal, problèmes 21 et 22).

## Workflow Git (GitHub Flow)

Le projet suit **GitHub Flow** : `main` est la seule branche permanente et reste toujours déployable. Le suivi des tâches se fait dans le [GitHub Project](https://github.com/users/spidermiriki/projects/6).

1. Chaque tâche est une **issue** du GitHub Project, avec le label de sa release (`release:v0.1`, `release:v0.2`…).
2. Une branche courte part de `main` **à jour** (`git switch main` puis `git pull`) et porte le numéro de l'issue : `<type>/<n°>-<description>`.
3. Les commits suivent les **Conventional Commits** : `feat(users): ...`, `fix(bookings): ...`, `docs: ...`.
4. Une **pull request** vers `main` contient `Closes #<n°>`. Elle est relue et commentée par l'autre membre avant le merge. En cas de conflit, on garde le travail des deux versions.
5. Après le merge, la branche est supprimée.

| Type | Usage | Exemple |
|------|-------|---------|
| `feat` | Nouvelle fonctionnalité | `feat/10-zitadel-auth` |
| `fix` | Correction de bug | `fix/42-collision-creneaux` |
| `test` | Ajout ou correction de tests | `test/7-testcontainers` |
| `docs` | Documentation | `docs/3-github-flow` |
| `ci` | Build, déploiement, GitHub Actions | `ci/6-github-actions` |
| `chore` | Maintenance, configuration | `chore/18-donnees-de-depart` |

Chaque release livrée reçoit un **tag de version** sur `main` (`v0.1`, `v0.2`, `v0.3`, `v1.0`).

## Déploiement

L'application est déployée en continu dès la séance 1 afin d'anticiper les problèmes d'hébergement.

Le frontend (Vercel) et le backend (Render, base PostgreSQL managée chez Neon) sont déployés séparément (#5) : chaque appel `/api/...` passe donc d'un domaine à l'autre (cross-origin).

Variables d'environnement à définir en plus de celles listées plus haut :

| Variable | Où | Valeur |
|----------|----|--------|
| `VITE_API_BASE_URL` | Vercel | URL du service Render (`https://clip-clap-l93o.onrender.com`), vide en local |
| `CORS_ALLOWED_ORIGIN_PATTERNS` | Render | Origines autorisées côté backend, séparées par des virgules (domaine de prod Vercel + pattern des previews **scopé à notre équipe**, ex. `https://clip-clap-gamma.vercel.app,https://clip-clap-*-homelos-projects.vercel.app`) — un motif non scopé laisserait n'importe quel projet Vercel nommé `clip-clap-xxx` passer le CORS |
| `SPRING_PROFILES_ACTIVE` | Render | `demo` : charge les créateurs de démonstration (voir « Données de démonstration ») |
| Connexion à la base (URL, utilisateur, mot de passe) | Render | Base PostgreSQL de production hébergée chez Neon (la base gratuite de Render a expiré). Renseignée dans le service Render, géré par Gedeon ; jamais versionnée |

URL de production :

- Site : https://clip-clap-gamma.vercel.app
- API : https://clip-clap-l93o.onrender.com (santé : `/actuator/health`)

Sur l'offre gratuite de Render, le service s'endort après une période sans requête : la tâche d'expiration ne tourne pas pendant ce temps. Les demandes en retard sont expirées au premier passage horaire après le réveil, sans perte.
