# Plan de tests

Les tests sont réalisés à la fin de chaque release avant le déploiement.
Ils couvrent les scénarios fonctionnels principaux décrits dans [fonctionnalites.md](fonctionnalites.md).

---

## v0.1 — Inscription, profil créateur, galerie

| # | Scénario | Résultat attendu |
|---|----------|------------------|
| 1 | Un visiteur s'inscrit en tant que client | Compte créé, connexion automatique, rôle client actif |
| 2 | Un visiteur s'inscrit en tant que créateur | Compte créé, profil créateur accessible |
| 3 | Un utilisateur se connecte avec de mauvais identifiants | Message d'erreur, pas d'accès |
| 4 | Un créateur remplit son profil (bio, ville, pays, zones) | Données enregistrées et visibles sur le profil public |
| 5 | Un créateur crée un album et uploade deux photos | Album visible avec les deux photos |
| 6 | Un visiteur consulte la galerie sans filtre | Tous les créateurs actifs sont affichés |
| 7 | Un visiteur filtre par type de prestation « Mariage » | Seuls les créateurs proposant ce type apparaissent |
| 8 | Un visiteur filtre par pays | Résultats limités au pays sélectionné |
| 9 | Un visiteur consulte le profil public d'un créateur | Bio, ville, pays, zones d'intervention et albums sont affichés (les prestations arrivent en v0.2 : scénario 10, #27) |

---

## v0.2 — Prestations, agenda, réservation, validation

| # | Scénario | Résultat attendu |
|---|----------|------------------|
| 10 | Un créateur crée une prestation (nom, durée, prix) | Prestation visible sur son profil public |
| 11 | Un créateur ajoute une option payante à une prestation | Option visible avec son supplément |
| 12 | Un créateur définit des créneaux libres dans son agenda | Créneaux sélectionnables par un client |
| 13 | Un créateur configure un préavis minimum de 48 h | Créneaux dans les 48 h suivantes non proposés au client |
| 14 | Un client réserve un créneau avec une prestation | Réservation créée avec statut « En attente » |
| 15 | Un créateur confirme une réservation | Statut passe à « Confirmée », créneau retiré du calendrier |
| 16 | Un créateur refuse une réservation | Statut passe à « Refusée », créneau libéré |
| 17 | Un client annule une réservation à plus de 48 h | Statut passe à « Annulée », créneau libéré |
| 18 | Un client annule une réservation à moins de 48 h | Statut passe à « Annulée (tardive) », créneau libéré |
| 19 | Une demande n'est pas traitée pendant 7 jours | Statut passe automatiquement à « Expirée », créneau libéré |
| 20 | Un créateur marque une prestation comme terminée | Statut passe à « Terminée », bouton d'avis déverrouillé |
| 21 | Deux clients tentent de réserver le même créneau en même temps | Un seul obtient la réservation, l'autre reçoit un refus |
| 22 | Un créateur tente de réserver ses propres prestations | Action bloquée |
| 23 | Un admin valide un compte créateur en attente | Créateur visible dans la galerie |
| 24 | Un admin refuse un compte créateur | Créateur non activé, n'apparaît pas dans la galerie |

---

## v0.3 — Réservation multiple et avis

| # | Scénario | Résultat attendu |
|---|----------|------------------|
| 25 | Un client réserve 2 créneaux en pack | Total avec 5 % de réduction affiché |
| 26 | Un client réserve 4 créneaux en pack | Total avec 10 % de réduction affiché |
| 27 | Un créneau du pack devient indisponible pendant la validation | Toute la réservation est refusée (atomicité) |
| 28 | Un client laisse un avis après une prestation terminée | Avis et note visibles sur le profil public du créateur |
| 29 | Un client tente de laisser un avis sans prestation terminée | Action bloquée |
| 30 | Un client tente de laisser un deuxième avis sur la même prestation | Action bloquée |
| 31 | Un client tente de laisser un avis plus de 30 jours après la fin | Action bloquée |
| 32 | Un utilisateur signale un avis inapproprié | Signalement enregistré, visible dans le back-office admin |
| 32 bis | Un visiteur ouvre l'accueil après des prestations terminées, évaluées et des demandes traitées (#163) | Créateurs actifs, prestations terminées, note moyenne et délai moyen de réponse affichés sous l'accroche |

---

## v1.0 — Back-office, badges et modération

| # | Scénario | Résultat attendu |
|---|----------|------------------|
| 33 | Un admin supprime un contenu signalé | Contenu retiré de la plateforme |
| 34 | Un admin lève un signalement | Signalement retiré, contenu maintenu |
| 35 | Un admin crée un nouveau type de prestation | Catégorie disponible dans les filtres et les formulaires |
| 36 | Un créateur atteint 10 avis avec une note moyenne ≥ 4,5 (#51) | Badge « Top créateur » affiché sur son profil |
| 37 | Un créateur répond à ses demandes en moins de 24 h en moyenne (#51) | Badge « Réponse rapide » affiché sur son profil |
| 38 | Un créateur a moins de 3 prestations terminées (#51) | Badge « Nouveau » affiché |
| 38 bis | Un créateur ouvre son tableau de bord (#179) | Note moyenne et nombre d'avis, délai moyen de réponse (même valeur que pour le badge « Réponse rapide ») et avis reçus du plus récent au plus ancien, sans donnée du client ; « — » sans avis ni demande traitée |
| 39 | Un admin suspend un compte utilisateur | Utilisateur ne peut plus se connecter, profil retiré de la galerie |
| 39 bis | Un admin ouvre le back-office (#52) | Comptes par rôle (dont suspendus), réservations par statut (un pack compte une réservation par créneau) et créateurs validés / en attente / refusés affichés |
| 40 | On tente de supprimer une prestation liée à une réservation confirmée | Action bloquée, message d'erreur |

---

## Tests automatisés

Correspondance entre chaque scénario et les tests qui le vérifient (audit du 25/12/2026, #175). Les classes backend sont dans `backend/src/test` (JUnit, Testcontainers, RestTestClient) ; les fichiers frontend dans `frontend/src` (Vitest, Testing Library). « — » : pas de test de ce côté.

| # | Tests backend | Tests frontend | Remarque |
|---|---------------|----------------|----------|
| 1 | `UserControllerIT` (`choisirRole_nouvelInscritClient…`, `me_premiereConnexionAvecRole…`) | `App.test`, `ProtectedRoute.test`, `role.test` | Inscription elle-même chez Zitadel |
| 2 | `UserControllerIT` (`choisirRole_nouvelInscritCreateur…`) ; `CreatorControllerTest` | `App.navigation.test` | |
| 3 | `UserControllerIT` (`me_tokenInvalide_renvoie401`) | — | Manuel : identifiants vérifiés par Zitadel |
| 4 | `CreatorControllerTest`, `CreatorProfileServiceImplTest` ; `GalleryControllerTest` (profil public) | `MonProfilCreateur.test`, `MonProfilCreateur.categories.test` | |
| 5 | `AlbumControllerTest` (`scenario5_…`), `AlbumServiceImplTest` | `MesAlbums.test` | Upload vers Cloudinary simulé |
| 6 | `GalleryControllerTest` (`getCreators_…`) | `Galerie.test` | |
| 7 | `GalleryControllerTest`, `AdminCategoryControllerTest`, `DemoDataIT` (`?categoryId=`) | `Galerie.test`, `catalog.test` | |
| 8 | `GalleryControllerTest` (`getCreators_filtresVilleEtPaysCombines`) | `Galerie.test`, `catalog.test` | |
| 9 | `GalleryControllerTest` (`getCreatorProfile_…`) | `ProfilPublic.test` | |
| 10, 11 | `OfferingControllerTest`, `OfferingApiTest` | `MesPrestations.test`, `ProfilPublic.test` | |
| 12 | `AvailabilityControllerTest`, `AvailabilityApiTest` | `MesDisponibilites.test` | |
| 13 | `AvailabilityControllerTest`, `AvailabilityApiTest` (`preavis_…`) | `MesDisponibilites.test` | |
| 14 | `BookingControllerTest` (`creer_…`), `BookingServiceImplTest` | `Reservation.test` | |
| 15 | `ConfirmationRetireLeCreneauIT`, `BookingControllerTest` (`accept_…`), `BookingServiceImplTest` (`accepter_…`) | `TableauDeBord.test` | Créneau retiré : tous modules réels (#175) |
| 16 | `ConfirmationRetireLeCreneauIT`, `BookingServiceImplTest` (`creer_creneauLibereApresRefus…`) | `TableauDeBord.test` | |
| 17 | `BookingControllerTest` (`cancel_…PlusDe48h…`), `BookingServiceImplTest` (`annuler_libereLeCreneau…`) | `MesReservations.test` | |
| 18 | `BookingControllerTest` (`cancel_moinsDe48h…`, `creatorBookings_apresUneAnnulationTardive…`) | `MesReservations.test`, `TableauDeBord.test` | |
| 19 | `BookingExpirationTest`, `BookingControllerTest` (`detail_apresExpirationAutomatique…`) | — | Horloge figée |
| 20 | `BookingCompletionTest`, `BookingCompletionListenerTest` | `TableauDeBord.test`, `AvisClient.test` | |
| 21 | `BookingServiceImplConcurrenceTest` | `Reservation.test` (409) | Index unique `uq_bookings_slot_active` |
| 22 | `BookingControllerTest` (`creer_createurReserveSaProprePrestation…`) | `Reservation.test`, `ProfilPublic.test` | |
| 23, 24 | `AdminCreatorControllerTest` (`scenario23_…`, `scenario24_…`) | `BackOffice.test` | |
| 25, 26 | `PackDiscountTest`, `BookingServiceImplTest` | `ReservationPack.test`, `promoPack.test` | |
| 27 | `BookingPackAtomiciteIT` | `ReservationPack.test` (refus du backend) | |
| 28 à 31 | `ReviewControllerTest` (une section par scénario) | `AvisClient.test`, `ProfilPublic.test` | Horloge figée pour les 30 jours |
| 32 | `ReportControllerTest` | `BoutonSignaler.test`, `SignalementsAdmin.test`, `ProfilPublic.test` | |
| 32 bis | `GalleryControllerTest` (`getStats_…`), `BookingResponseListenerTest` | `StatsAccueil.test` | |
| 33, 34 | `ReportControllerTest` (`scenario33_…`, `scenario34_…`), `AlbumControllerTest`, `ReviewControllerTest` | `SignalementsAdmin.test` | |
| 35 | `AdminCategoryControllerTest` | `CategoriesAdmin.test` | |
| 36 | `BadgeServiceTest` (`dixAvisMoyenneQuatreEtDemi_…`, `neufAvisParfaits_…`, `moyenneJusteSousLeSeuil_…`) | `Badges.test`, `ProfilPublic.test` | Seuils testés de part et d'autre (10 avis, moyenne 4,5 sans arrondi) |
| 37 | `BadgeServiceTest` (`delaiMoyenSousVingtQuatreHeures_…`, `delaiMoyenDeVingtQuatreHeures_…`, `demandesSansReponse_…`) | `Badges.test`, `ProfilPublic.test` | Strictement moins de 24 h ; demandes sans réponse ignorées |
| 38 | `BadgeServiceTest` (`deuxPrestationsTerminees_…`, `troisPrestationsTerminees_…`), `GalleryControllerTest` (badges du profil public) | `Badges.test`, `ProfilPublic.test` | |
| 38 bis | `ReceivedReviewsControllerTest` | `TableauDeBord.test` (section « #179 »), `format.test` (`formatDelai`) | Délai calculé par la requête du badge « Réponse rapide » ; route réservée aux créateurs (403) |
| 39 | `AdminSuspensionIT` (de bout en bout : suspension, 403 « Compte suspendu », retrait de la galerie, réactivation), `AdminUserControllerTest`, `UserApiTest` (`suspend_…`, `reactivate_…`), `SuspendedAccountIT` | `ComptesAdmin.test`, `App.test` (page « compte suspendu »), `api.test` | Un compte administrateur ne peut pas être suspendu (409) |
| 39 bis | `AdminStatsControllerTest` | `StatistiquesAdmin.test`, `BackOffice.test` | |
| 40 | `OfferingControllerTest` (section « Scénario 40 ») ; `BookingForeignKeysTest` (prestation d'une réservation refusée : suppression permise) | `MesPrestations.test` | |

**Tests de structure et d'infrastructure** :
- `ModularityTests` : `ApplicationModules.verify()`, aucun cycle entre modules et aucun accès aux packages `internal` d'un autre module ;
- `CorsIT` : CORS entre le frontend (Vercel) et l'API (Render), y compris sur les routes protégées ;
- `ActuatorHealthIT` : `/actuator/health` répond sans authentification ;
- `DemoDataIT` : les données de démonstration se rejouent sans doublon et apparaissent dans la galerie, les filtres et les profils ;
- `ReservationSansRoleDansLeJetonIT` : de bout en bout, un client dont le rôle n'est pas dans le jeton mais dans `userinfo` voit son compte créé, puis réserve (#146) ;
- `BookingSlotUsageCheckerTest` : un créneau lié à une réservation en attente ou confirmée ne peut pas être supprimé.

---

## Résultats sur le déploiement

Tests manuels sur https://clip-clap-gamma.vercel.app, avec des comptes client, créateur et admin de test.

### v0.3 — 01/01/2027 (#47)

| # | Résultat | Remarque |
|---|----------|----------|
| 25, 26 | OK | Total, réduction de 5 % puis 10 %, prix réduit enregistré sur chaque réservation du pack |
| 27 | OK | Pack refusé en entier quand un de ses créneaux est pris entre-temps |
| 28, 29, 30 | OK | Avis visible sur le profil public ; pas de formulaire sans prestation terminée ni pour un deuxième avis |
| 31 | Non testable en ligne | Demande une prestation terminée depuis plus de 30 jours ; couvert par `ReviewControllerTest` (horloge figée) |
| 32 | OK | Signalement visible dans le back-office |
| 32 bis | OK | Chiffres de l'accueil affichés |

## Notes

- Les tests manuels (scénarios 1 à 40, dont 32 bis et 39 bis) sont réalisés sur l'environnement déployé en ligne à la fin de chaque release.
- Les tests automatisés couvrent tous les scénarios sauf le 3 (Zitadel) et ceux encore en cours (voir le tableau). Ils sont écrits en même temps que le code, lancés avec `./gradlew test` (dans `backend/`) et exécutés en CI à chaque pull request vers `main`.
- Outils : **JUnit** (tests unitaires), **Mockito** (stubs et mocks), **RestTestClient** (contrôleurs REST), **Spring Modulith** (`ModularityTests` et `@ApplicationModuleTest`), **Testcontainers** (PostgreSQL).
- Les tests qui ont besoin de la base importent `TestcontainersConfiguration` (`@Import(TestcontainersConfiguration.class)`) : chaque lancement démarre une base `postgres:17-alpine` jetable, la même image que `compose.yaml`, indépendante de la base locale. Seul Docker doit être lancé.
