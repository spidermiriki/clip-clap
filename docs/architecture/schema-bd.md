# Schéma physique de la base de données

Projet **Clic & Clap** — version **v1.0**

La base est une **PostgreSQL 17** unique, partagée par tous les modules du monolithe. Les tables sont créées au démarrage de l'application par [`schema.sql`](../../backend/src/main/resources/schema.sql) (`spring.sql.init.mode=always`, instructions `CREATE … IF NOT EXISTS`) et lues ou écrites avec `JdbcClient`, en SQL explicite et paramétré.

Chaque table appartient à **un seul module**. Seul ce module y accède directement ; les autres passent par son API publique.

**Exception assumée.** Le module `bookings` lit la table `availability_slots` du module `offerings` en jointure SQL (`BookingRepository`) pour obtenir les dates du créneau d'une réservation (périodes réservées, expiration automatique, tri des listes), en lecture seule. Il n'y écrit jamais : la vérification qu'un créneau existe et peut être réservé passe par `AvailabilityApi`, et l'anti-collision repose sur un index de `bookings`. Spring Modulith ne contrôle que les dépendances entre classes Java, pas le SQL : cette jointure ne casse donc pas `ModularityTests`, d'où cette mention explicite.

> Ce schéma décrit exactement `schema.sql`. Il est mis à jour à chaque release qui ajoute ou modifie des tables.

---

## Diagramme

```mermaid
erDiagram
    users ||--o| creator_profiles : "a un profil"
    creator_profiles ||--o{ albums : "possède"
    albums ||--o{ media : "contient"
    creator_profiles ||--o{ creator_categories : "propose"
    categories ||--o{ creator_categories : "classe"
    creator_profiles ||--o{ offerings : "propose"
    offerings ||--o{ offering_options : "a pour options"
    categories |o--o{ offerings : "classe"
    creator_profiles ||--o{ availability_slots : "ouvre"
    creator_profiles ||--o| scheduling_settings : "règle"
    users ||--o{ bookings : "réserve ou reçoit"
    offerings |o--o{ bookings : "réservée"
    availability_slots |o--o{ bookings : "occupé par"
    bookings ||--o{ booking_status_history : "trace"
    bookings ||--o| booking_responses : "attend une réponse"
    booking_packs |o--o{ bookings : "regroupe"
    bookings ||--o| reviewable_bookings : "terminée"
    reviewable_bookings ||--o| reviews : "évaluée par"
    users ||--o{ reports : "signale"

    users {
        BIGSERIAL id PK
        VARCHAR(255) email UK "NOT NULL"
        VARCHAR(255) sub UK "NOT NULL, identifiant Zitadel"
        VARCHAR(20) role "NOT NULL, CLIENT | CREATOR | ADMIN"
        BOOLEAN suspended "NOT NULL, défaut FALSE"
        TIMESTAMPTZ created_at "NOT NULL, défaut now()"
    }

    categories {
        SERIAL id PK
        VARCHAR(100) name UK "NOT NULL"
    }

    creator_profiles {
        BIGINT user_id PK, FK "→ users.id"
        VARCHAR(100) display_name "NOT NULL"
        VARCHAR(500) photo_url
        TEXT bio
        VARCHAR(100) city "indexé"
        VARCHAR(100) country "indexé"
        VARCHAR(500) service_areas
        VARCHAR(20) validation_status "NOT NULL, PENDING | VALIDATED | REJECTED"
        VARCHAR(500) rejection_reason
    }

    creator_categories {
        BIGINT creator_id PK, FK "→ creator_profiles.user_id"
        INTEGER category_id PK, FK "→ categories.id"
    }

    albums {
        BIGSERIAL id PK
        BIGINT creator_id FK "→ creator_profiles.user_id, indexé"
        VARCHAR(100) name "NOT NULL"
        TIMESTAMPTZ created_at "NOT NULL, défaut now()"
    }

    media {
        BIGSERIAL id PK
        BIGINT album_id FK "→ albums.id, indexé"
        VARCHAR(500) url "NOT NULL"
        VARCHAR(255) cloudinary_public_id "NOT NULL"
        VARCHAR(10) media_type "NOT NULL, PHOTO | VIDEO"
        TIMESTAMPTZ created_at "NOT NULL, défaut now()"
    }

    offerings {
        BIGSERIAL id PK
        BIGINT creator_id FK "→ creator_profiles.user_id, indexé"
        VARCHAR(100) name "NOT NULL"
        INTEGER duration_minutes "NOT NULL, > 0"
        NUMERIC base_price "NOT NULL, (10,2), >= 0"
        INTEGER category_id FK "→ categories.id, facultatif"
        TIMESTAMPTZ created_at "NOT NULL, défaut now()"
    }

    offering_options {
        BIGSERIAL id PK
        BIGINT offering_id FK "→ offerings.id, indexé"
        VARCHAR(100) name "NOT NULL"
        NUMERIC extra_price "NOT NULL, (10,2), >= 0"
    }

    availability_slots {
        BIGSERIAL id PK
        BIGINT creator_id FK "→ creator_profiles.user_id"
        TIMESTAMPTZ starts_at "NOT NULL"
        TIMESTAMPTZ ends_at "NOT NULL, > starts_at"
        TIMESTAMPTZ created_at "NOT NULL, défaut now()"
    }

    scheduling_settings {
        BIGINT creator_id PK, FK "→ creator_profiles.user_id"
        INTEGER min_notice_hours "NOT NULL, 0 à 720"
        INTEGER buffer_minutes "NOT NULL, 0 à 480"
    }

    bookings {
        BIGSERIAL id PK
        BIGINT client_id FK "→ users.id, indexé"
        BIGINT creator_id FK "→ users.id, indexé"
        BIGINT offering_id FK "→ offerings.id, ON DELETE SET NULL"
        BIGINT slot_id FK "→ availability_slots.id, ON DELETE SET NULL"
        NUMERIC total_price "(10,2), prix figé"
        VARCHAR(20) status "NOT NULL, EN_ATTENTE | CONFIRMEE | REFUSEE | ANNULEE | EXPIREE | TERMINEE"
        TIMESTAMPTZ created_at "NOT NULL, défaut now()"
        VARCHAR(500) refusal_message "facultatif"
        BOOLEAN late_cancellation "NOT NULL, défaut false"
        BIGINT booking_pack_id FK "→ booking_packs.id, facultatif, indexé"
    }

    booking_packs {
        BIGSERIAL id PK
        BIGINT client_id FK "→ users.id"
        BIGINT creator_id FK "→ users.id"
        BIGINT offering_id FK "→ offerings.id, ON DELETE SET NULL"
        TIMESTAMPTZ created_at "NOT NULL, défaut now()"
    }

    reviewable_bookings {
        BIGINT booking_id PK, FK "→ bookings.id"
        BIGINT client_id FK "→ users.id, indexé"
        BIGINT creator_id FK "→ users.id"
        TIMESTAMPTZ completed_at "NOT NULL"
    }

    booking_responses {
        BIGINT booking_id PK, FK "→ bookings.id"
        BIGINT creator_id FK "→ users.id"
        TIMESTAMPTZ requested_at "NOT NULL"
        TIMESTAMPTZ responded_at "NULL sans réponse"
    }

    reviews {
        BIGSERIAL id PK
        BIGINT booking_id FK, UK "→ reviewable_bookings.booking_id"
        SMALLINT rating "NOT NULL, 1 à 5"
        VARCHAR(1000) comment "NOT NULL"
        TIMESTAMPTZ created_at "NOT NULL, défaut now()"
        TIMESTAMPTZ updated_at "NULL tant que non modifié"
    }

    reports {
        BIGSERIAL id PK
        BIGINT reporter_id FK "→ users.id"
        VARCHAR(10) target_type "NOT NULL, MEDIA | REVIEW"
        BIGINT target_id "NOT NULL, sans clé étrangère"
        VARCHAR(500) reason "facultatif"
        TIMESTAMPTZ created_at "NOT NULL, défaut now()"
    }

    booking_status_history {
        BIGSERIAL id PK
        BIGINT booking_id FK "→ bookings.id, indexé"
        BIGINT actor_id FK "→ users.id, NULL si automatique"
        VARCHAR(20) previous_status "NULL à la création"
        VARCHAR(20) new_status "NOT NULL"
        TIMESTAMPTZ changed_at "NOT NULL, défaut now()"
    }
```

**Légende** : `PK` clé primaire, `FK` clé étrangère, `UK` contrainte d'unicité. `||--o|` : un vers zéro ou un ; `||--o{` : un vers zéro ou plusieurs.

---

## Tables

### `users` — module `users`

Un compte de la plateforme, quel que soit son rôle.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `id` | `BIGSERIAL` | clé primaire |
| `email` | `VARCHAR(255)` | `NOT NULL`, `UNIQUE` |
| `sub` | `VARCHAR(255)` | `NOT NULL`, `UNIQUE` |
| `role` | `VARCHAR(20)` | `NOT NULL`, `CHECK (role IN ('CLIENT', 'CREATOR', 'ADMIN'))` |
| `suspended` | `BOOLEAN` | `NOT NULL`, défaut `FALSE` |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL`, défaut `now()` |

> L'authentification est déléguée à Zitadel : aucun mot de passe n'est stocké dans notre base. Un compte est identifié par `sub`, l'identifiant du compte chez Zitadel (claim `sub` du token). Les autres modules obtiennent l'`id` d'un utilisateur à partir de son `sub` avec `UserApi.findIdBySub`.

### `categories` — module `catalog`

Les types de prestation utilisés par les filtres de la galerie (mariage, sport, clip…).

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `id` | `SERIAL` | clé primaire |
| `name` | `VARCHAR(100)` | `NOT NULL`, `UNIQUE` |

Index unique `uq_categories_name_lower` sur `lower(name)` (#50) : « mariage » est refusé si « Mariage » existe. L'administrateur crée, renomme et supprime les catégories depuis le back-office (`/api/admin/categories`). Supprimer une catégorie utilisée est permis : `ON DELETE CASCADE` la retire des créateurs (`creator_categories`) et `ON DELETE SET NULL` des prestations (`offerings.category_id`).

### `creator_profiles` — module `creators`

Le profil d'un utilisateur au rôle `CREATOR`. La clé primaire est aussi la clé étrangère vers `users` : un compte a au plus un profil créateur.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `user_id` | `BIGINT` | clé primaire, `REFERENCES users (id) ON DELETE CASCADE` |
| `display_name` | `VARCHAR(100)` | `NOT NULL` |
| `photo_url` | `VARCHAR(500)` | — |
| `bio` | `TEXT` | — |
| `city` | `VARCHAR(100)` | index `idx_creator_profiles_city`, et index d'expression `idx_creator_profiles_city_normalisee` sur `lower(trim(city))` (filtre de la galerie) |
| `country` | `VARCHAR(100)` | index `idx_creator_profiles_country`, et index d'expression `idx_creator_profiles_country_normalisee` sur `lower(trim(country))` (filtre de la galerie) |
| `service_areas` | `VARCHAR(500)` | — |
| `validation_status` | `VARCHAR(20)` | `NOT NULL`, défaut `'VALIDATED'`, `CHECK (validation_status IN ('PENDING', 'VALIDATED', 'REJECTED'))` |
| `rejection_reason` | `VARCHAR(500)` | — |

> `validation_status` vaut `VALIDATED` par défaut en v0.1 (activation automatique). La validation par l'administrateur arrive en v0.2.

### `creator_categories` — module `creators`

Table d'association : les types de prestation proposés par chaque créateur (relation plusieurs-à-plusieurs).

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `creator_id` | `BIGINT` | `NOT NULL`, `REFERENCES creator_profiles (user_id) ON DELETE CASCADE` |
| `category_id` | `INTEGER` | `NOT NULL`, `REFERENCES categories (id) ON DELETE CASCADE` |

Clé primaire composée : `(creator_id, category_id)`.

### `albums` — module `creators`

Les albums photo d'un créateur.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `id` | `BIGSERIAL` | clé primaire |
| `creator_id` | `BIGINT` | `NOT NULL`, `REFERENCES creator_profiles (user_id) ON DELETE CASCADE`, index `idx_albums_creator` |
| `name` | `VARCHAR(100)` | `NOT NULL` |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL`, défaut `now()` |

### `media` — module `creators`

Les photos (et plus tard les vidéos) d'un album. Le fichier est stocké sur Cloudinary ; la base garde son URL et son identifiant Cloudinary.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `id` | `BIGSERIAL` | clé primaire |
| `album_id` | `BIGINT` | `NOT NULL`, `REFERENCES albums (id) ON DELETE CASCADE`, index `idx_media_album` |
| `url` | `VARCHAR(500)` | `NOT NULL` |
| `cloudinary_public_id` | `VARCHAR(255)` | `NOT NULL` |
| `media_type` | `VARCHAR(10)` | `NOT NULL`, défaut `'PHOTO'`, `CHECK (media_type IN ('PHOTO', 'VIDEO'))` |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL`, défaut `now()` |

### `offerings` — module `offerings`

Les prestations à prix fixe d'un créateur (#27) : nom, durée et prix de base, affichées sur son profil public.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `id` | `BIGSERIAL` | clé primaire |
| `creator_id` | `BIGINT` | `NOT NULL`, `REFERENCES creator_profiles (user_id) ON DELETE CASCADE`, index `idx_offerings_creator` |
| `name` | `VARCHAR(100)` | `NOT NULL` |
| `duration_minutes` | `INTEGER` | `NOT NULL`, `CHECK (duration_minutes > 0)` |
| `base_price` | `NUMERIC(10,2)` | `NOT NULL`, `CHECK (base_price >= 0)`, en euros |
| `category_id` | `INTEGER` | facultatif, `REFERENCES categories (id) ON DELETE SET NULL` (#123, ajoutée par `ALTER TABLE … ADD COLUMN IF NOT EXISTS`) |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL`, défaut `now()` |

### `offering_options` — module `offerings`

Les options payantes d'une prestation (ex. drone, retouches avancées), chacune avec son supplément.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `id` | `BIGSERIAL` | clé primaire |
| `offering_id` | `BIGINT` | `NOT NULL`, `REFERENCES offerings (id) ON DELETE CASCADE`, index `idx_offering_options_offering` |
| `name` | `VARCHAR(100)` | `NOT NULL` |
| `extra_price` | `NUMERIC(10,2)` | `NOT NULL`, `CHECK (extra_price >= 0)`, en euros |

### `availability_slots` — module `offerings`

Les créneaux libres d'un créateur (#28). Les heures sont stockées en `TIMESTAMPTZ`, saisies et affichées à l'heure de Bruxelles. Le module `bookings` les référence par `availability_slots.id` (`slot_id`).

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `id` | `BIGSERIAL` | clé primaire |
| `creator_id` | `BIGINT` | `NOT NULL`, `REFERENCES creator_profiles (user_id) ON DELETE CASCADE`, index `idx_availability_slots_creator (creator_id, starts_at)` |
| `starts_at` | `TIMESTAMPTZ` | `NOT NULL` |
| `ends_at` | `TIMESTAMPTZ` | `NOT NULL`, `CHECK (ends_at > starts_at)` |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL`, défaut `now()` |

### `scheduling_settings` — module `offerings`

Le préavis minimum et la marge entre deux rendez-vous d'un créateur (#28). Sans ligne, les deux valent 0.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `creator_id` | `BIGINT` | clé primaire, `REFERENCES creator_profiles (user_id) ON DELETE CASCADE` |
| `min_notice_hours` | `INTEGER` | `NOT NULL`, défaut 0, `CHECK (min_notice_hours BETWEEN 0 AND 720)` |
| `buffer_minutes` | `INTEGER` | `NOT NULL`, défaut 0, `CHECK (buffer_minutes BETWEEN 0 AND 480)` |

### `bookings` — module `bookings`

Les demandes de réservation d'un client pour une prestation et un créneau d'un créateur (#29). Le prix total est figé au moment de la réservation : modifier la prestation ensuite ne change pas une réservation existante.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `id` | `BIGSERIAL` | clé primaire |
| `client_id` | `BIGINT` | `NOT NULL`, `REFERENCES users (id) ON DELETE CASCADE`, index `idx_bookings_client` |
| `creator_id` | `BIGINT` | `NOT NULL`, `REFERENCES users (id) ON DELETE CASCADE`, index `idx_bookings_creator` |
| `offering_id` | `BIGINT` | toujours renseigné à la création (#29) ; `REFERENCES offerings (id) ON DELETE SET NULL` (contrainte `bookings_offering_id_fkey`, #133) |
| `slot_id` | `BIGINT` | toujours renseigné à la création (#29) ; `REFERENCES availability_slots (id) ON DELETE SET NULL` (contrainte `bookings_slot_id_fkey`, #133) ; index unique partiel `uq_bookings_slot_active (slot_id) WHERE status IN ('EN_ATTENTE', 'CONFIRMEE')` : anti-collision, une seule réservation active à la fois sur un créneau, qu'elle le devienne à la création ou à la confirmation (#30) |
| `total_price` | `NUMERIC(10,2)` | prix de base + options choisies, figé à la création (#29) ; pour un pack, réduction de 5 % ou 10 % déduite (#43) |
| `status` | `VARCHAR(20)` | `NOT NULL`, défaut `'EN_ATTENTE'`, `CHECK (status IN ('EN_ATTENTE', 'CONFIRMEE', 'REFUSEE', 'ANNULEE', 'EXPIREE', 'TERMINEE'))` |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL`, défaut `now()` |
| `refusal_message` | `VARCHAR(500)` | facultatif, renseigné si le créateur refuse la demande avec un message (#31), visible du client (#34) |
| `late_cancellation` | `BOOLEAN` | `NOT NULL`, défaut `FALSE` ; `TRUE` si le client annule à moins de 48 h du début du créneau (#35), signalé au créateur sur son tableau de bord (#152) |
| `booking_pack_id` | `BIGINT` | facultatif, `REFERENCES booking_packs (id) ON DELETE SET NULL`, index `idx_bookings_pack` ; renseigné pour chaque créneau d'une réservation en pack (#41), `NULL` pour une réservation simple |

`ON DELETE SET NULL` : supprimer une prestation ou un créneau garde les réservations passées (refusées, annulées, expirées, terminées), avec leur prix figé — c'est pourquoi `offering_id`/`slot_id` restent nullables même si #29 les renseigne toujours à la création. Les deux contraintes sont recréées à chaque démarrage par un `ALTER TABLE … DROP CONSTRAINT IF EXISTS …, ADD CONSTRAINT …`, pour corriger une table créée avant #133.

**Expiration automatique (#36).** Une tâche planifiée du module `bookings` (`BookingExpirationScheduler`, toutes les heures) passe en `EXPIREE` les demandes `EN_ATTENTE` créées depuis plus de 7 jours, ainsi que celles dont le créneau a déjà commencé. Le créneau est alors libéré : l'index `uq_bookings_slot_active` ne porte plus sur cette réservation. Chaque expiration est inscrite dans `booking_status_history` avec un `actor_id` à `NULL`.

### `booking_status_history` — module `bookings`

Le journal des changements de statut (#39) : une ligne par transition réussie, jamais modifiée.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `id` | `BIGSERIAL` | clé primaire |
| `booking_id` | `BIGINT` | `NOT NULL`, `REFERENCES bookings (id) ON DELETE CASCADE`, index `idx_booking_status_history_booking` |
| `actor_id` | `BIGINT` | facultatif, `REFERENCES users (id)` ; l'utilisateur à l'origine du changement, `NULL` pour une transition automatique (expiration, #36). La contrainte `NOT NULL` d'origine (#39) est retirée à chaque démarrage par `ALTER COLUMN actor_id DROP NOT NULL` |
| `previous_status` | `VARCHAR(20)` | `NULL` pour la création ; mêmes valeurs que `bookings.status` |
| `new_status` | `VARCHAR(20)` | `NOT NULL` ; mêmes valeurs que `bookings.status` |
| `changed_at` | `TIMESTAMPTZ` | `NOT NULL`, défaut `now()` |

### `booking_packs` — module `bookings`

Une réservation multiple en pack (#41) : plusieurs créneaux de la même prestation, réservés en une seule demande. Chaque créneau reste une ligne de `bookings`, avec son propre statut ; `booking_packs` ne porte que ce qui leur est commun.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `id` | `BIGSERIAL` | clé primaire |
| `client_id` | `BIGINT` | `NOT NULL`, `REFERENCES users (id) ON DELETE CASCADE` |
| `creator_id` | `BIGINT` | `NOT NULL`, `REFERENCES users (id) ON DELETE CASCADE` |
| `offering_id` | `BIGINT` | `REFERENCES offerings (id) ON DELETE SET NULL` |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL`, défaut `now()` |

### `reviewable_bookings` — module `reputation`

Les réservations terminées qui ouvrent droit à un avis (#45). Le module `reputation` ne lit pas la table `bookings` : il remplit celle-ci lui-même en écoutant l'événement `BookingStatusChanged` de `bookings` (passage à `TERMINEE`), après le commit de la transaction. Une réservation terminée avant l'ajout de cette table n'y figure pas et n'ouvrira donc jamais droit à un avis : choix assumé (revue de #158), car la base en ligne ne contenait aucune réservation au déploiement ; un rattrapage n'est pas prévu.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `booking_id` | `BIGINT` | clé primaire, `REFERENCES bookings (id) ON DELETE CASCADE` ; un même événement reçu deux fois est ignoré (`ON CONFLICT DO NOTHING`) |
| `client_id` | `BIGINT` | `NOT NULL`, `REFERENCES users (id) ON DELETE CASCADE`, index `idx_reviewable_bookings_client` ; seul ce client peut laisser l'avis |
| `creator_id` | `BIGINT` | `NOT NULL`, `REFERENCES users (id) ON DELETE CASCADE` ; le créateur évalué |
| `completed_at` | `TIMESTAMPTZ` | `NOT NULL` ; passage à Terminée, point de départ des 30 jours pour laisser un avis |
| `moderated_at` | `TIMESTAMPTZ` | `NULL` sauf si l'avis de cette réservation a été supprimé par l'administrateur (#48) : le client ne peut alors plus en laisser un nouveau (409), et la réservation n'est plus proposée à évaluer |

### `booking_responses` — module `reputation`

Le délai de réponse des créateurs (#163), pour le chiffre « délai moyen de réponse » de l'accueil. Comme `reviewable_bookings`, la table est remplie par `reputation` en écoutant `BookingStatusChanged`, après le commit : `requested_at` à la création de la demande (`EN_ATTENTE`), `responded_at` à sa confirmation ou à son refus par le créateur. Une expiration ou une annulation par le client n'est pas une réponse. Chaque réservation compte pour une demande : un pack de 4 créneaux compte donc pour 4 réponses dans le délai moyen. Les créateurs suspendus en sont exclus, comme de la note moyenne. Une réservation créée avant l'ajout de cette table n'y figure pas. Supprimer la réservation supprime sa ligne.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `booking_id` | `BIGINT` | clé primaire, `REFERENCES bookings (id) ON DELETE CASCADE` ; une même création reçue deux fois est ignorée (`ON CONFLICT DO NOTHING`) |
| `creator_id` | `BIGINT` | `NOT NULL`, `REFERENCES users (id) ON DELETE CASCADE` ; le créateur qui doit répondre |
| `requested_at` | `TIMESTAMPTZ` | `NOT NULL` ; création de la demande |
| `responded_at` | `TIMESTAMPTZ` | `NULL` tant que le créateur n'a ni confirmé ni refusé ; seule la première réponse compte |

### `reviews` — module `reputation`

Les avis et notes des clients (#45), affichés sur le profil public du créateur sans aucune donnée du client.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `id` | `BIGSERIAL` | clé primaire |
| `booking_id` | `BIGINT` | `NOT NULL`, `UNIQUE` (un seul avis par prestation terminée), `REFERENCES reviewable_bookings (booking_id) ON DELETE CASCADE` |
| `rating` | `SMALLINT` | `NOT NULL`, `CHECK (rating BETWEEN 1 AND 5)` |
| `comment` | `VARCHAR(1000)` | `NOT NULL` ; texte sans espaces de début ni de fin, jamais vide |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL`, défaut `now()` ; doit tomber dans les 30 jours après `completed_at` |
| `updated_at` | `TIMESTAMPTZ` | `NULL` tant que l'avis n'a pas été modifié ; un avis reste modifiable et supprimable par son auteur après les 30 jours |

> **Badges (#51)** : aucune table. Ils sont recalculés à chaque lecture du profil public à partir de `reviewable_bookings` (« Nouveau » : moins de 3 prestations terminées, un pack comptant une prestation par créneau) de `reviews` (« Top créateur » : au moins 10 avis et une moyenne exacte, non arrondie, d'au moins 4,5) et de `booking_responses` (« Réponse rapide » : délai moyen strictement inférieur à 24 h, mesuré comme celui de l'accueil, sur les demandes confirmées ou refusées).

### `reports` — module `moderation`

Les signalements de contenus (#46) : un utilisateur connecté signale un média ou un avis, et le back-office regroupe les signalements ouverts par contenu (`GET /api/admin/reports`). L'administrateur les traite par contenu (#48) : il supprime le contenu ou lève les signalements, et dans les deux cas tous les signalements ouverts du contenu sont clôturés, jamais supprimés. Le module `moderation` ne lit ni `media` ni `reviews` : il vérifie que le contenu existe, et en obtient l'aperçu, par l'API publique du module qui le possède.

| Colonne | Type | Contraintes |
|---------|------|-------------|
| `id` | `BIGSERIAL` | clé primaire |
| `reporter_id` | `BIGINT` | `NOT NULL`, `REFERENCES users (id) ON DELETE CASCADE` ; jamais affiché dans le back-office |
| `target_type` | `VARCHAR(10)` | `NOT NULL`, `CHECK (target_type IN ('MEDIA', 'REVIEW'))` |
| `target_id` | `BIGINT` | `NOT NULL` ; identifiant du média ou de l'avis. Pas de clé étrangère, car la colonne désigne l'une ou l'autre table selon `target_type` ; un contenu supprimé depuis reste listé, sans aperçu |
| `reason` | `VARCHAR(500)` | facultatif ; motif libre |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL`, défaut `now()` |
| `resolved_at` | `TIMESTAMPTZ` | `NULL` tant que le signalement est ouvert ; date du traitement par l'administrateur (#48) |
| `resolution` | `VARCHAR(20)` | `NULL` tant que le signalement est ouvert, sinon `CHECK (resolution IN ('CONTENT_DELETED', 'DISMISSED'))` : contenu supprimé, ou signalement levé et contenu conservé |
| `resolved_by` | `BIGINT` | `REFERENCES users (id) ON DELETE SET NULL` ; administrateur qui a traité le signalement |

Contrainte `UNIQUE (reporter_id, target_type, target_id)` : un utilisateur ne signale qu'une fois le même contenu, y compris après la clôture (un signalement levé ne se répète pas). Index `idx_reports_target` sur `(target_type, target_id)` pour regrouper les signalements par contenu.

### Suppressions en cascade

Supprimer un compte supprime son profil créateur, puis ses albums, puis leurs médias, ainsi que ses associations de catégories, ses prestations avec leurs options et ses signalements. Supprimer une catégorie supprime seulement ses associations avec les créateurs, et retire la catégorie des prestations qui l'utilisaient. Supprimer une prestation ou un créneau retire la référence des réservations qui les utilisaient (`SET NULL`), sans les supprimer. Supprimer une réservation supprime son droit à un avis, puis l'avis lui-même.

---

## Données de départ

[`data.sql`](../../backend/src/main/resources/data.sql) insère 6 catégories au démarrage, seulement si la table `categories` est vide (#50) : une catégorie supprimée ou renommée par l'administrateur ne réapparaît pas au redémarrage. Mariage, Événementiel, Sport, Produit, Clip, Portrait.

---

## Tables prévues dans les prochaines releases

Aucune pour le moment : les tables prévues jusqu'à la v0.3 (packs, avis et notes, signalements) sont toutes décrites ci-dessus.
