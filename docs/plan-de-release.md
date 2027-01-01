# Plan de release

## Vue d'ensemble

| Version | Séances | Contenu | Livraison |
|---------|---------|---------|-----------|
| **Cadrage** | S1 | Nom, docs, wireframes, dépôt GitHub | S1 |
| **v0.1 (MVP)** | S2 à S4 | Authentification et rôles, profil créateur avec pays et zones, albums et photos, galerie avec filtres | S4 |
| **v0.2** | S5 à S7 | Prestations à prix fixe, agenda et disponibilités, réservation d'un créneau sans collision, statuts, tableaux de bord, validation des créateurs, annulation et expiration automatique | S7 |
| **v0.3** | S8 à S9 | Réservation multiple avec total et promo dégressive, options payantes, avis et notes | S9 |
| **v1.0** | S10 à S11 | Modération et signalement, gestion des catégories, badges automatiques, statistiques admin, suspension des comptes, tests complets, documentation finale | S11 |
| **Bonus** (si le temps le permet) | — | Favoris, vidéos par lien, recherche avancée | — |

---

## Détail par séance

### Cadrage — Séance 1
**Objectif :** Poser les bases du projet avant tout développement.

- [ ] Choisir le nom du projet et créer le dépôt GitHub privé
- [ ] Ajouter l'enseignant comme collaborateur
- [ ] Rédiger la documentation initiale (fonctionnalités, plan de release, wireframes, tests)
- [ ] Mettre en place la convention de branches et les règles de travail en binôme
- [ ] Confirmer l'hébergement avec l'enseignant (VM école ou Render pour le backend et la base PostgreSQL, Vercel pour le frontend, reliés par CORS) (cf. #5)
- [ ] Ajouter `Dockerfile`, `compose.yaml`, `.env.example` et `.gitignore` sur la branche `chore/deploiement-initial`
- [ ] Déployer un backend Spring Boot vide (répondant à `GET /actuator/health → 200`)
- [ ] Compléter la section Installation et lancement du README

---

### v0.1 (MVP) — Séances 2 à 4
**Objectif :** Une application consultable avec profils, albums et galerie filtrée.

> En v0.1, les comptes créateurs sont activés automatiquement. La validation manuelle par l'admin est introduite en v0.2. Des données de départ (créateurs et albums) sont ajoutées en S4 pour les tests.

#### Séance 2
- [x] **(Gedeon)** Inscription et connexion des utilisateurs
- [x] **(Gedeon)** Gestion des rôles client et créateur
- [x] **(Francisco)** Création et modification du profil créateur (bio, ville, pays, zones d'intervention)

#### Séance 3
- [x] **(Francisco)** Galerie publique avec liste des créateurs
- [x] **(Francisco)** Filtres : type de prestation, ville, pays, type de média
- [x] **(Francisco)** Création d'albums et upload de photos (suppression et vidéos reportées en v0.2, #94)
- [x] **(Gedeon)** Protection des routes par rôle (API et frontend), gestion de la session côté React

#### Séance 4
- [x] **(Francisco)** Profil public d'un créateur (bio, ville, pays, zones, albums ; les tarifs indicatifs sont remplacés par les prestations à prix fixe en v0.2, #27)
- [x] **(Les deux)** Données de départ pour les tests (quelques créateurs et albums pré-remplis)
- [x] **Déploiement v0.1 + tests**

---

### v0.2 — Séances 5 à 7
**Objectif :** Le flux de réservation complet avec agenda et anti-collision.

> **Livrée.** Toutes les fonctionnalités de la v0.2 sont mergées dans `main` (issue, puis PR entre parenthèses). Tests sur le déploiement réalisés, tag `v0.2` sur le merge de #156 et release publiée le 23/12/2026 (#40).

#### Séance 5
- [x] **(Francisco)** Création de prestations à prix fixe par le créateur (nom, durée, prix, options payantes), affichées sur le profil public à la place des tarifs indicatifs (#27, PR #119) ; catégorie d'une prestation (#123, PR #124)
- [x] **(Francisco)** Gestion des disponibilités : le créateur définit ses créneaux libres et son préavis minimum (#28, PR #128)
- [x] **(Francisco)** Reporté de la v0.1 : suppression de photos et d'albums, ajout de vidéos (#94, PR #125 et #131) ; choix des types de prestation dans « Mon profil » (#87, PR #122)
- [x] **(Les deux)** Reporté de la v0.1 : exclusion des créateurs suspendus de la galerie sans charger tous les créateurs validés (#98 : méthode `UserApi` par Gedeon, PR #118, puis `catalog` par Francisco, PR #120)
- [x] **(Gedeon)** Interface de réservation : le client choisit une prestation et un créneau disponible (#29, PR #135)
- [x] **(Gedeon)** Anti-collision : un créneau confirmé n'est plus réservable ; marge entre deux rendez-vous (s'appuie sur les disponibilités exposées par `offerings`) (#30, PR #139)
- [x] **(Francisco)** Suppression d'un créneau bloquée tant qu'il a une réservation en attente ou confirmée (#136, PR #137)
- [x] **(Francisco)** Rechargement des pages à chaque nouveau jeton de session (#129, PR #130)
- [x] **(Francisco)** Données de démonstration : prestations et créneaux (#141, PR #142)

#### Séance 6
- [x] **(Gedeon)** API d'acceptation et de refus des demandes reçues, avec message de refus facultatif (module `bookings`) (#31, PR #144)
- [x] **(Francisco)** Tableau de bord créateur (page) : demandes reçues, boutons accepter ou refuser (#32, PR #140)
- [x] **(Francisco)** Validation des comptes créateurs par l'administrateur (#33, PR #121)

#### Séance 7
- [x] **(Gedeon)** Tableau de bord client : suivi des statuts (En attente, Confirmée, Refusée, Annulée, Expirée, Terminée) (#34, PR #148)
- [x] **(Gedeon)** Annulation par le client (gratuite jusqu'à 48 h avant, marquée « tardive » après) (#35, PR #149)
- [x] **(Gedeon)** Expiration automatique : demande non traitée après 7 jours, ou dont le créneau a commencé → statut Expirée, créneau libéré (#36, PR #150)
- [x] **(Gedeon)** API pour marquer une prestation comme terminée (#37, PR #151)
- [x] **(Francisco)** Bouton « Marquer comme terminée » sur le tableau de bord créateur (#38, PR #145)
- [x] **(Francisco)** Annulation tardive signalée sur le tableau de bord créateur (#152, PR #153)
- [x] **(Gedeon)** Journal des changements de statut (qui, quand, de quel statut vers quel statut) : base du module `bookings` (#39, PR #126), complétée par `ON DELETE SET NULL` sur la prestation et le créneau (#133, PR #134)
- [x] **(Francisco)** Correction : compte local créé quand le rôle n'est que dans userinfo, et non dans le jeton d'accès ; sans lui, les réservations répondaient 404 (#146, PR #147)
- [x] **(Gedeon)** Identification de l'utilisateur connecté centralisée dans `UserApi`, à la place des trois `CurrentUser` dupliqués dans `creators`, `offerings` et `bookings` (#127, PR #155)
- [x] **Déploiement v0.2 + tests** (#40)

---

### v0.3 — Séances 8 à 9
**Objectif :** Réservations avancées et réputation.

> **Livrée le 01/01/2027.** Toutes les fonctionnalités de la v0.3 sont mergées dans `main` (issue, puis PR entre parenthèses). Tests sur le déploiement réussis (scénarios 25 à 32 bis, voir [tests.md](tests.md#résultats-sur-le-déploiement)), tag `v0.3` sur le merge de #169 (#47).

#### Séance 8
- [x] **(Gedeon)** Réservation multiple : sélectionner plusieurs créneaux en une seule fois (#41, PR #157) ; marge entre les créneaux d'un pack et ordre d'insertion contre l'interblocage (PR #162)
- [x] **(Gedeon)** Total calculé automatiquement (prestations + options) (#43, PR #166)
- [x] **(Gedeon)** Promo dégressive : 5 % dès 2 rendez-vous, 10 % dès 4 — sans paiement en ligne (#43, PR #166)
- [x] **(Gedeon)** Atomicité : si un créneau du pack n'est plus libre, toute la réservation est refusée (#44, PR #167)

#### Séance 9
- [x] **(Francisco)** Avis et notes (texte + note de 1 à 5, dans les 30 jours suivant le statut Terminée) (#45, PR #158)
- [x] **(Francisco)** Bouton « Signaler » sur les avis et les médias, contenus signalés dans le back-office (#46, PR #159)
- [x] **(Francisco)** Statistiques publiques de la page d'accueil : créateurs actifs, prestations terminées, note moyenne, délai de réponse (#76, PR #160 pour les créateurs actifs ; #163, PR #164 pour les trois autres chiffres)
- [x] **(Francisco et Gedeon)** Avertissements oxlint `set-state-in-effect` supprimés et règle passée en erreur (#138, PR #161, #165, #168)
- [x] **Déploiement v0.3 + tests** (#47)

---

### v1.0 — Séances 10 à 11
**Objectif :** Version finale prête pour la livraison.

> **État au 29/12/2026.** Les cases cochées sont mergées dans `main` (issue, puis PR entre parenthèses).
> En revue : suspension des comptes, partie back-office (#174, PR #177 ; l'API du module `users` est mergée, PR #184).

#### Séance 10
- [x] **(Francisco)** API de traitement des signalements (module `moderation`) et boutons du back-office : supprimer le contenu ou lever le signalement (#48, PR #170 ; l'écran séparé #49 a été fermé)
- [x] **(Francisco)** Gestion des catégories de prestation : ajout, renommage, suppression, nom unique sans tenir compte de la casse (#50, PR #171)
- [x] **(Francisco)** Badges automatiques sur les profils créateurs (Nouveau, Top créateur, Réponse rapide) (#51, PR #173)
- [x] **(Francisco)** Statistiques admin (nombre d'utilisateurs par rôle, réservations par statut, créateurs validés / en attente) (#52, PR #172)

#### Séance 11
- [ ] **(Gedeon + Francisco)** Suspension et réactivation d'un compte : API du module `users` (Gedeon, PR #184), écran et routes du back-office (Francisco, PR #177 en revue) (#174) — scénario 39
- [x] **(Francisco)** Note, avis et délai de réponse sur le tableau de bord créateur (#179, PR #183)
- [x] Tests complets : chaque scénario de [tests.md](tests.md) relié à ses tests automatisés (#175, PR #176)
- [ ] Corrections de bugs
- [x] Documentation finale mise à jour, alignée sur le code (#178, PR #180)
- [x] **(Gedeon)** Nouveau design, avec trois palettes au choix (#181, PR #182)
- [ ] **Déploiement v1.0 + validation finale**

---

## Definition of Done

Pour chaque release, une version est considérée comme livrée si et seulement si :

1. Toutes les fonctionnalités prévues sont **opérationnelles**
2. Les **tests** correspondants sont réalisés (voir [docs/tests.md](tests.md))
3. L'application est **déployée en ligne** et accessible

---

## Répartition des responsabilités

Le travail est réparti **par module** du monolithe modulaire : chaque module a un seul responsable, qui en écrit le code backend et les pages frontend associées, sauf changement de responsable indiqué dans le [journal des modifications](#journal-des-modifications). L'autre membre relit les pull requests. Les modules communiquent uniquement via leur API publique ou par événements (vérifié par `ModularityTests`), ce qui évite de modifier les mêmes fichiers en parallèle.

| Module | Responsable | Contenu |
|--------|-------------|---------|
| `users` | Dassi Kouam Gedeon | Inscription, connexion, rôles, sécurité, suspension des comptes |
| `bookings` | Dassi Kouam Gedeon | Réservation simple et multiple, total et promo, acceptation et refus, anti-collision, annulation, expiration, statut Terminée, journal des changements de statut |
| `reputation` | Dassi Kouam Gedeon | Avis, notes, badges automatiques |
| `moderation` | Dassi Kouam Gedeon | Signalements des avis et des médias |
| `creators` | Derouck Arredondo Francisco Homero | Profil créateur (bio, pays, zones), albums, upload des médias, statut de validation |
| `offerings` | Derouck Arredondo Francisco Homero | Prestations à prix fixe, options payantes, agenda, disponibilités, préavis minimum, marge entre rendez-vous |
| `catalog` | Derouck Arredondo Francisco Homero | Galerie publique, filtres, gestion des catégories |
| `admin` | Derouck Arredondo Francisco Homero | Back-office : validation des créateurs, traitement des signalements, catégories, statistiques, suspension des comptes |

**Pages frontend (wireframes)** : Gedeon — 02, 03, 05, 06, 09 ; Francisco — 01, 04, 07, 08, 10, 11, 12.

**En commun** : données de départ, déploiement, tests complets et documentation finale.

---

## Suivi des releases

- Le projet suit **GitHub Flow** : une branche courte par issue, partie de `main` et nommée `<type>/<n°>-<description>`, puis une pull request vers `main` contenant `Closes #<n°>`, relue par l'autre membre. Le détail est dans le [README](../README.md#workflow-git-github-flow).
- Chaque issue et chaque PR porte un label **`release:<version>`** (`release:cadrage`, `release:v0.1`, …, `release:v1.0`). Ce label remplace les milestones comme moyen de rattacher une tâche à sa release.
- Une release est livrée quand sa Definition of Done est remplie. Elle reçoit alors un **tag** sur `main` (`v0.1`, `v0.2`, `v0.3`, `v1.0`).

---

## Journal des modifications

| Date | Version concernée | Modification | Raison |
|------|-------------------|--------------|--------|
| 2026-09-21 | Toutes | Remplacement du modèle « demande + devis libre » par des **prestations à prix fixe** créées par le créateur | Permet un total calculable, une promo de pack cohérente et clarifie le cycle de vie des statuts |
| 2026-09-21 | v0.2 | Ajout d'un **agenda avec anti-collision** (créneaux libres, préavis minimum, marge entre rendez-vous) | Fonctionnalité centrale pour un vrai outil de réservation |
| 2026-09-21 | v0.1 | Ajout du **pays et des zones d'intervention** sur le profil créateur, filtre correspondant dans la galerie | Différenciation des créateurs à l'international |
| 2026-09-21 | v0.3 | Ajout de la **réservation multiple** avec total automatique et promo dégressive (5 % / 10 %) | Offre une vraie valeur ajoutée par rapport à un simple formulaire |
| 2026-09-21 | v0.2 | Ajout de l'**annulation par le client** (gratuite jusqu'à 48 h, tardive après) et de l'**expiration automatique** (7 jours sans réponse) | Complète le cycle de vie d'une réservation et évite les créneaux bloqués indéfiniment |
| 2026-09-21 | v1.0 | Ajout des **badges automatiques** (Nouveau, Top créateur, Réponse rapide) | Enrichit la réputation sans écran supplémentaire |
| 2026-09-21 | Bonus | **Favoris, vidéos par lien, statistiques admin, recherche avancée** déplacés en bonus | Allègement pour tenir les délais ; ces fonctionnalités ne bloquent pas le cœur du projet |
| 2026-10-05 | v1.0 S10 | **Statistiques admin** rapatriées du Bonus vers v1.0 S10 | Cohérence avec la section 4.4 de fonctionnalites.md où elles font partie du périmètre normal |
| 2026-10-05 | v0.2 S7 | Ajout du **journal des changements de statut** (qui, quand, de quel statut vers quel statut) | Règle d'intégrité déjà documentée dans fonctionnalites.md §6 mais absente du plan de release |
| 2026-10-05 | Cadrage S1 | Décision hébergement : VM école prioritaire, sinon Render + Neon + Cloudflare Pages (tout gratuit, sans CB) ; ajout des tâches de déploiement initial en S1 | Contrainte projet : déploiement en ligne dès S1, zéro dépense |
| 2026-10-12 | Toutes | Répartition du travail **par module** (un responsable par module) au lieu de par fonctionnalité : la galerie, les filtres, les catégories et les statistiques admin passent à Francisco ; l'acceptation et le refus, l'anti-collision, l'expiration, le statut Terminée et le journal des statuts passent à Gedeon | Le module `bookings` était partagé entre les deux membres, ce qui créait des conflits et brouillait l'historique des contributions |
| 2026-10-12 | Toutes | Passage de la convention `main` / `develop` / `feature/*` au workflow **GitHub Flow** (branches courtes liées aux issues, PR vers `main`, tag par release) et suivi des tâches dans **GitHub Projects** | Workflow imposé par les consignes du cours ; la branche `develop` a été supprimée |
| 2026-10-19 | Toutes | **Milestones remplacés par des labels `release:<version>`** sur toutes les issues et PRs ; ajout du workflow `pr-labels.yml` (vérifie la présence du label sur chaque PR) | Demande du professeur |
| 2026-10-19 | Cadrage S1 | Hébergement du frontend : **Cloudflare Pages remplacé par Render** (Static Sites) — cf. [architecture-c4.md](architecture/architecture-c4.md) et issue #60 en cours | Cohérence avec la décision d'infrastructure ; #60 tranche si le frontend est finalement servi par Spring Boot |
| 2026-11-11 | Cadrage S1 | Frontend servi par Spring Boot : build React embarqué dans le `.jar`, **un seul service Render** au lieu d'un Static Site séparé (#60) | Render Service Previews ne crée qu'un aperçu par service : un seul service montre l'API et le frontend ensemble |
| 2026-11-12 | v0.1 → v0.2 et v0.3 | Ajustements de périmètre de la v0.1 : suppression de photos et d'albums, et vidéos → v0.2 (#94) ; choix des types de prestation dans « Mon profil » → v0.2 (#87) ; tarifs indicatifs du profil public → v0.2, avec les prestations à prix fixe (#27) ; statistiques de l'accueil → v0.3 (#76) ; optimisation de l'exclusion des créateurs suspendus → v0.2 (#98) | Livrer à temps une v0.1 testée : ces points dépendent de fonctionnalités prévues plus tard (prestations, réputation) ou ne bloquent pas l'usage de la v0.1 |
| 2026-11-16 | Cadrage S1 | Hébergement : **frontend sur Vercel, backend seul sur Render**, reliés par CORS (#5, #106, #107, #108, #109) ; remplace la décision du 11/11 (frontend embarqué dans le `.jar`, #60) | Demande de l'enseignant (deux origines distinctes) |
| 2026-11-27 | v0.2 | Règles de travail : **pas de PR sans issue assignée** (avant de coder, vérifier l'assignation et qu'aucune branche ni PR de l'autre membre ne couvre déjà l'issue) ; **revue formelle obligatoire** (« Approve » dans GitHub, un simple commentaire ne vaut pas approbation) ; les avertissements oxlint `set-state-in-effect` (#138) sont **reportés en v0.3** | Doublon #132 / #134 : la même correction (`ON DELETE SET NULL` sur `bookings`) a été codée en parallèle par les deux membres, et #132 a été fermée au profit de #134 ; une approbation par commentaire n'apparaît pas dans l'historique de revue de la PR |
| 2026-12-13 | v0.2 | **Fonctionnalités de la v0.2 terminées** (#31 à #38, plus la correction #146, l'annulation tardive côté créateur #152 et le refactoring #127, PR #155) ; livraison suivie dans #40, tag `v0.2` après les tests sur le déploiement | #127 devait passer en v0.3, mais #155 a été mergée avant le tag (voir le problème 24 du [journal des problèmes](journal-problemes.md)) : elle fait donc partie de la v0.2 |
| 2026-12-23 | v0.3 | **Fonctionnalités de la v0.3 mergées ou en revue** : packs (#41, #43, #44), avis (#45), signalements (#46), statistiques de l'accueil (#76, complétées par #163) ; livraison suivie dans #47 | Base de production passée de Render à Neon après l'expiration de la base gratuite de Render |
| 2026-12-25 | v1.0 | **Badges automatiques** (#51) attribués à Francisco, responsable du module `reputation` (la ligne de la séance 10 indiquait Gedeon) ; **statistiques admin** (#52) rouvertes, car fermées le 03/12 sans PR alors que la fonctionnalité n'existait pas | Faire correspondre le plan au tableau des modules et à l'assignation des issues |
| 2026-12-25 | v1.0 | **Module `notifications` retiré** (#178) : il ne contenait que `package-info.java`, aucune fonctionnalité n'en dépendait, et le service d'e-mails sort du périmètre. Ajouts à la séance 11 : suspension des comptes (#174), tableau de bord créateur (#179), tests complets (#175) et documentation finale (#178) | Audit du 25/12 : scénario 39 sans fonctionnalité, « Note — » codée en dur sur le tableau de bord, documentation en retard sur le code |
| 2026-12-29 | v1.0 | Changement de responsable : les modules `reputation` et `moderation` passent de Francisco à **Gedeon** | Décision du binôme |
| 2027-01-01 | v0.2, v0.3 | **v0.2 et v0.3 livrées** : tests sur le déploiement de la v0.3 réussis (scénarios 25 à 32 bis ; le 31 n'est pas testable en ligne) ; tag `v0.3` posé sur le merge de #169, comme `v0.2` sur celui de #156 | Clôture des livraisons #40 et #47 ; les tests ont porté sur la version déployée, qui contient déjà la v1.0 |
