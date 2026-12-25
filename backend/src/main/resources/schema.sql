-- Schéma : comptes, profils créateurs, catégories, albums et médias (v0.1), prestations (v0.2).
-- Les tables des versions suivantes (agenda, réservations, avis, signalements)
-- seront ajoutées au fil des releases.

-- Module users
CREATE TABLE IF NOT EXISTS users (
    id            BIGSERIAL    PRIMARY KEY,
    email         VARCHAR(255) NOT NULL UNIQUE,
    -- Identifiant du compte chez Zitadel (claim sub du token) : aucun mot de passe n'est stocké
    sub           VARCHAR(255) NOT NULL UNIQUE,
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('CLIENT', 'CREATOR', 'ADMIN')),
    suspended     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
-- Index partiel : accélère findAllSuspendedIds (#98), les suspendus restant peu nombreux
CREATE INDEX IF NOT EXISTS idx_users_suspended ON users (id) WHERE suspended;

-- Module catalog
CREATE TABLE IF NOT EXISTS categories (
    id   SERIAL       PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE
);
-- Gérées par l'administrateur (#50) : « Mariage » et « mariage » ne peuvent pas coexister
CREATE UNIQUE INDEX IF NOT EXISTS uq_categories_name_lower ON categories (lower(name));

-- Module creators
CREATE TABLE IF NOT EXISTS creator_profiles (
    user_id           BIGINT       PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    display_name      VARCHAR(100) NOT NULL,
    photo_url         VARCHAR(500),
    bio               TEXT,
    city              VARCHAR(100),
    country           VARCHAR(100),
    service_areas     VARCHAR(500),
    -- Validation automatique en v0.1, par l'administrateur à partir de la v0.2
    validation_status VARCHAR(20)  NOT NULL DEFAULT 'VALIDATED'
                      CHECK (validation_status IN ('PENDING', 'VALIDATED', 'REJECTED')),
    rejection_reason  VARCHAR(500)
);

CREATE INDEX IF NOT EXISTS idx_creator_profiles_city    ON creator_profiles (city);
CREATE INDEX IF NOT EXISTS idx_creator_profiles_country ON creator_profiles (country);
-- Filtres de la galerie (#14) : même expression que la requête, sans quoi ces index ne servent pas
CREATE INDEX IF NOT EXISTS idx_creator_profiles_city_normalisee    ON creator_profiles (lower(trim(city)));
CREATE INDEX IF NOT EXISTS idx_creator_profiles_country_normalisee ON creator_profiles (lower(trim(country)));

CREATE TABLE IF NOT EXISTS creator_categories (
    creator_id  BIGINT  NOT NULL REFERENCES creator_profiles (user_id) ON DELETE CASCADE,
    category_id INTEGER NOT NULL REFERENCES categories (id) ON DELETE CASCADE,
    PRIMARY KEY (creator_id, category_id)
);

CREATE TABLE IF NOT EXISTS albums (
    id         BIGSERIAL    PRIMARY KEY,
    creator_id BIGINT       NOT NULL REFERENCES creator_profiles (user_id) ON DELETE CASCADE,
    name       VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_albums_creator ON albums (creator_id);

CREATE TABLE IF NOT EXISTS media (
    id                   BIGSERIAL    PRIMARY KEY,
    album_id             BIGINT       NOT NULL REFERENCES albums (id) ON DELETE CASCADE,
    url                  VARCHAR(500) NOT NULL,
    cloudinary_public_id VARCHAR(255) NOT NULL,
    media_type           VARCHAR(10)  NOT NULL DEFAULT 'PHOTO' CHECK (media_type IN ('PHOTO', 'VIDEO')),
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_media_album ON media (album_id);

-- Module offerings (v0.2)
-- Prestations à prix fixe d'un créateur (#27), avec leurs options payantes
CREATE TABLE IF NOT EXISTS offerings (
    id               BIGSERIAL     PRIMARY KEY,
    creator_id       BIGINT        NOT NULL REFERENCES creator_profiles (user_id) ON DELETE CASCADE,
    name             VARCHAR(100)  NOT NULL,
    duration_minutes INTEGER       NOT NULL CHECK (duration_minutes > 0),
    base_price       NUMERIC(10,2) NOT NULL CHECK (base_price >= 0),
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_offerings_creator ON offerings (creator_id);

-- Catégorie facultative d'une prestation (#123). ALTER plutôt qu'une colonne du CREATE : la table
-- peut déjà exister (déploiement de #27). Une catégorie inconnue est refusée par la clé étrangère.
ALTER TABLE offerings ADD COLUMN IF NOT EXISTS category_id INTEGER REFERENCES categories (id) ON DELETE SET NULL;

CREATE TABLE IF NOT EXISTS offering_options (
    id          BIGSERIAL     PRIMARY KEY,
    offering_id BIGINT        NOT NULL REFERENCES offerings (id) ON DELETE CASCADE,
    name        VARCHAR(100)  NOT NULL,
    extra_price NUMERIC(10,2) NOT NULL CHECK (extra_price >= 0)
);

CREATE INDEX IF NOT EXISTS idx_offering_options_offering ON offering_options (offering_id);

-- Créneaux libres d'un créateur (#28), en TIMESTAMPTZ : affichés et saisis à l'heure de Bruxelles.
-- Le module bookings les référence par availability_slots.id (slot_id).
CREATE TABLE IF NOT EXISTS availability_slots (
    id         BIGSERIAL   PRIMARY KEY,
    creator_id BIGINT      NOT NULL REFERENCES creator_profiles (user_id) ON DELETE CASCADE,
    starts_at  TIMESTAMPTZ NOT NULL,
    ends_at    TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (ends_at > starts_at)
);

CREATE INDEX IF NOT EXISTS idx_availability_slots_creator ON availability_slots (creator_id, starts_at);

-- Préavis minimum et marge entre deux rendez-vous, par créateur (#28) ; sans ligne, les deux valent 0
CREATE TABLE IF NOT EXISTS scheduling_settings (
    creator_id       BIGINT  PRIMARY KEY REFERENCES creator_profiles (user_id) ON DELETE CASCADE,
    min_notice_hours INTEGER NOT NULL DEFAULT 0 CHECK (min_notice_hours BETWEEN 0 AND 720),
    buffer_minutes   INTEGER NOT NULL DEFAULT 0 CHECK (buffer_minutes BETWEEN 0 AND 480)
);

-- Module bookings (v0.2)
-- Statuts possibles : EN_ATTENTE, CONFIRMEE, REFUSEE, ANNULEE, EXPIREE, TERMINEE (#39)
CREATE TABLE IF NOT EXISTS bookings (
    id          BIGSERIAL   PRIMARY KEY,
    client_id   BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    creator_id  BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    -- Prestation et créneau réservés (contrat de #29 avec @spidermiriki). Toujours renseignés à la
    -- création (#29), mais restent nullable : ON DELETE SET NULL (#133) doit pouvoir les vider si la
    -- prestation ou le créneau est supprimé après coup (réservation refusée, annulée, expirée ou
    -- terminée) sans effacer l'historique ni le prix figé de la réservation.
    offering_id BIGINT REFERENCES offerings (id) ON DELETE SET NULL,
    slot_id     BIGINT REFERENCES availability_slots (id) ON DELETE SET NULL,
    -- Prix total figé au moment de la réservation (#29) : une prestation modifiée ensuite ne change
    -- pas le prix d'une réservation existante.
    total_price NUMERIC(10, 2),
    status      VARCHAR(20) NOT NULL DEFAULT 'EN_ATTENTE'
                CHECK (status IN ('EN_ATTENTE', 'CONFIRMEE', 'REFUSEE', 'ANNULEE', 'EXPIREE', 'TERMINEE')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- La table a pu être créée avant #133, sans ON DELETE : CREATE TABLE IF NOT EXISTS ne touche plus
-- ses contraintes. Rejouable à chaque démarrage : chaque contrainte est supprimée puis recréée
-- (noms générés par PostgreSQL, <table>_<colonne>_fkey), dans une seule instruction par contrainte.
ALTER TABLE bookings
    DROP CONSTRAINT IF EXISTS bookings_offering_id_fkey,
    ADD CONSTRAINT bookings_offering_id_fkey FOREIGN KEY (offering_id) REFERENCES offerings (id) ON DELETE SET NULL;
ALTER TABLE bookings
    DROP CONSTRAINT IF EXISTS bookings_slot_id_fkey,
    ADD CONSTRAINT bookings_slot_id_fkey FOREIGN KEY (slot_id) REFERENCES availability_slots (id) ON DELETE SET NULL;

-- Message de refus facultatif (#31), visible du client (#34)
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS refusal_message VARCHAR(500);

-- Annulation par le client à moins de 48 h du créneau (#35), visible du créateur
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS late_cancellation BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS idx_bookings_client  ON bookings (client_id);
CREATE INDEX IF NOT EXISTS idx_bookings_creator ON bookings (creator_id);
-- Anti-collision (#30, scénario 21) : un créneau ne peut avoir qu'une seule réservation active
-- (En attente ou Confirmée) à la fois — qu'elle le devienne à la création ou à la confirmation.
-- Remplace l'index posé par #39 (qui ne portait que sur CONFIRMEE, DROP INDEX car le nom change).
DROP INDEX IF EXISTS uq_bookings_slot_confirmee;
CREATE UNIQUE INDEX IF NOT EXISTS uq_bookings_slot_active ON bookings (slot_id)
    WHERE status IN ('EN_ATTENTE', 'CONFIRMEE');

-- Journal des changements de statut (#39) : une ligne par transition réussie, jamais modifiée
CREATE TABLE IF NOT EXISTS booking_status_history (
    id              BIGSERIAL   PRIMARY KEY,
    booking_id      BIGINT      NOT NULL REFERENCES bookings (id) ON DELETE CASCADE,
    actor_id        BIGINT      REFERENCES users (id),
    -- NULL pour la première entrée (création de la réservation)
    previous_status VARCHAR(20) CHECK (previous_status IN ('EN_ATTENTE', 'CONFIRMEE', 'REFUSEE', 'ANNULEE', 'EXPIREE', 'TERMINEE')),
    new_status      VARCHAR(20) NOT NULL CHECK (new_status IN ('EN_ATTENTE', 'CONFIRMEE', 'REFUSEE', 'ANNULEE', 'EXPIREE', 'TERMINEE')),
    changed_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- actor_id devient facultatif (#36) : NULL pour une transition automatique (expiration), pas
-- déclenchée par un utilisateur. Rejouable à chaque démarrage, y compris sur une base déjà créée
-- avant #36 avec la contrainte NOT NULL d'origine.
ALTER TABLE booking_status_history ALTER COLUMN actor_id DROP NOT NULL;

CREATE INDEX IF NOT EXISTS idx_booking_status_history_booking ON booking_status_history (booking_id);

-- Réservation multiple en pack (#41) : regroupe plusieurs lignes bookings (une par créneau, même
-- machine à états et mêmes règles qu'une réservation simple) créées en une seule demande. Ne porte
-- que ce qui est commun au pack ; le détail (statut, créneau...) reste sur chaque booking.
CREATE TABLE IF NOT EXISTS booking_packs (
    id          BIGSERIAL   PRIMARY KEY,
    client_id   BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    creator_id  BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    offering_id BIGINT REFERENCES offerings (id) ON DELETE SET NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

ALTER TABLE bookings ADD COLUMN IF NOT EXISTS booking_pack_id BIGINT REFERENCES booking_packs (id) ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS idx_bookings_pack ON bookings (booking_pack_id);

-- Module reputation (v0.3)
-- Réservations terminées qui ouvrent droit à un avis (#45), alimentées par l'événement
-- BookingStatusChanged (passage à TERMINEE) : reputation ne lit pas la table bookings.
-- completed_at fait partir le délai de 30 jours.
CREATE TABLE IF NOT EXISTS reviewable_bookings (
    booking_id   BIGINT      PRIMARY KEY REFERENCES bookings (id) ON DELETE CASCADE,
    client_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    creator_id   BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    completed_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_reviewable_bookings_client ON reviewable_bookings (client_id);
-- Avis supprimé par l'administrateur (#48) : le client ne peut plus en laisser un sur cette réservation
ALTER TABLE reviewable_bookings ADD COLUMN IF NOT EXISTS moderated_at TIMESTAMPTZ;

-- Avis et notes (#45) : un seul par réservation terminée (clé unique sur booking_id)
CREATE TABLE IF NOT EXISTS reviews (
    id         BIGSERIAL     PRIMARY KEY,
    booking_id BIGINT        NOT NULL UNIQUE REFERENCES reviewable_bookings (booking_id) ON DELETE CASCADE,
    rating     SMALLINT      NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment    VARCHAR(1000) NOT NULL,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ
);

-- Délai de réponse des créateurs (#163), alimenté par BookingStatusChanged comme les avis :
-- requested_at à la création de la demande, responded_at à la confirmation ou au refus du créateur.
-- Une expiration ou une annulation par le client n'est pas une réponse (responded_at reste NULL).
CREATE TABLE IF NOT EXISTS booking_responses (
    booking_id   BIGINT      PRIMARY KEY REFERENCES bookings (id) ON DELETE CASCADE,
    creator_id   BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    requested_at TIMESTAMPTZ NOT NULL,
    responded_at TIMESTAMPTZ
);

-- Module moderation (v0.3)
-- Signalements d'un média ou d'un avis (#46). Pas de clé étrangère vers la cible, dont la table
-- dépend du type : son existence est vérifiée par l'API publique du module concerné.
-- Une personne ne signale qu'une fois le même contenu (clé unique).
CREATE TABLE IF NOT EXISTS reports (
    id          BIGSERIAL   PRIMARY KEY,
    reporter_id BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    target_type VARCHAR(10) NOT NULL CHECK (target_type IN ('MEDIA', 'REVIEW')),
    target_id   BIGINT      NOT NULL,
    reason      VARCHAR(500),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (reporter_id, target_type, target_id)
);

CREATE INDEX IF NOT EXISTS idx_reports_target ON reports (target_type, target_id);

-- Traitement par l'administrateur (#48) : un signalement est clôturé, jamais supprimé. resolution vaut
-- CONTENT_DELETED (contenu supprimé) ou DISMISSED (signalement levé, contenu conservé). La clé unique
-- reste valable après clôture : un signalement levé ne se répète pas pour la même personne.
ALTER TABLE reports ADD COLUMN IF NOT EXISTS resolved_at TIMESTAMPTZ;
ALTER TABLE reports ADD COLUMN IF NOT EXISTS resolution VARCHAR(20)
    CHECK (resolution IN ('CONTENT_DELETED', 'DISMISSED'));
ALTER TABLE reports ADD COLUMN IF NOT EXISTS resolved_by BIGINT REFERENCES users (id) ON DELETE SET NULL;
