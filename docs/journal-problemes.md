# Journal des problèmes

**Projet** : Clic & Clap — Derouck Arredondo Francisco Homero · Dassi Kouam Gedeon
**Cours** : Développement web avancé 2025-26

Ce journal recense les problèmes rencontrés pendant le projet, leur analyse et la solution retenue. Il sert de base à la section « analyse des problèmes rencontrés et des solutions apportées » du rapport final.

Chaque entrée suit le même plan : **description**, **cause**, **solution**, **règle retenue**.

| # | Problème | Domaine | Date |
|---|----------|---------|------|
| 1 | Cycle de dépendance `creators` ↔ `offerings` | Architecture | Septembre 2026 |
| 2 | Disque plein : image Docker PostgreSQL corrompue | Environnement | 2026-10-09 |
| 3 | Import IcePanel bloqué | Documentation | Octobre 2026 |
| 4 | Convention `main` / `develop` au lieu de GitHub Flow | Git | 2026-10-12 |
| 5 | Documentation déjà mergée écrasée par une PR | Git | 2026-10-12 |
| 6 | Fournisseur d'identité : Zitadel imposé | Sécurité | Octobre 2026 |
| 7 | Version de Java et nom du package racine | Build | 2026-10-12 |
| 8 | `main` cassé par une PR mergée sans CI | CI / tests | 2026-10-17 |
| 9 | Dépôt dans OneDrive : fichiers verrouillés | Environnement | Octobre 2026 |
| 10 | Ports 8080 et 5173 déjà occupés en local | Environnement | 2026-10-16 |
| 11 | Endpoint Zitadel d'attribution de rôle déprécié | Sécurité | 2026-10-29 |
| 12 | Rôle et e-mail absents du profil OIDC côté React | Sécurité | 2026-11-09 |
| 13 | `package-lock.json` régénéré sous Windows : build Linux de la CI cassé | Build / CI | 2026-10-21 |
| 14 | Disque saturé par Docker, Docker Desktop planté | Environnement | 2026-11-09 |
| 15 | Travail cru perdu : branche jamais poussée, ancien dossier ouvert | Git | 2026-11-09 |
| 16 | PR empilées : la CI ne tourne pas | CI / tests | 2026-11-12 |
| 17 | E-mails de vérification Zitadel non reçus | Sécurité | 2026-11-12 |
| 18 | Compte local non créé si le rôle existe déjà dans Zitadel | Sécurité | 2026-11-12 |
| 19 | `npm ci` lancé pendant que le serveur de dev tournait | Environnement | 2026-11-12 |
| 20 | Accents corrompus dans les scripts SQL sous Windows | Build / tests | 2026-11-12 |
| 21 | Mauvaise URL du backend Render | Déploiement | 2026-11-17 |
| 22 | Variable Vercel nommée `VOTE_API_BASE_URL` au lieu de `VITE_API_BASE_URL` | Déploiement | 2026-11-17 |
| 23 | PR #150 mergée malgré une demande de changements | Git / revue | 2026-12-05 |
| 24 | PR #155 mergée avant le tag demandé en revue | Git / revue | 2026-12-13 |

---

## 1. Cycle de dépendance `creators` ↔ `offerings`

**Description.** Dans la première conception, `creators` dépendait de `offerings` (pour lister les types de prestation d'un créateur) et `offerings` dépendait de `creators` (pour vérifier qu'un créateur est validé). Spring Modulith interdit les cycles : `ApplicationModules.verify()` fait échouer le test de structure.

**Cause.** Deux préoccupations étaient mélangées : le profil du créateur d'un côté, l'assemblage des données publiques de la galerie de l'autre.

**Solution.** Création d'un module `catalog`, en lecture seule, qui agrège les données publiques de `creators`, `offerings` et `reputation`. Aucun module ne dépend de `catalog`, le cycle disparaît (voir [architecture-c4.md](architecture/architecture-c4.md)).

**Règle retenue.** Une vue qui agrège plusieurs modules devient un module de lecture à part, dont personne ne dépend.

---

## 2. Disque plein : image Docker PostgreSQL corrompue

**Description.** Le premier lancement des tests a échoué : le conteneur PostgreSQL s'arrêtait immédiatement avec `exec format error`. Le commit du squelette a lui aussi échoué.

**Cause.** Le disque `C:` était plein (0 Go libre). L'image `postgres:17` avait été téléchargée pendant ce manque de place : son script de démarrage faisait 0 octet. Même après suppression et nouveau téléchargement, Docker réutilisait la couche corrompue de son cache.

**Solution.** Libération d'espace disque, puis passage à l'image `postgres:17-alpine`, dont les couches sont différentes (même version majeure de PostgreSQL).

**Règle retenue.** Vérifier l'espace disque avant un build ou un téléchargement d'images, et lire le journal du conteneur (`docker logs`) avant de chercher dans le code.

---

## 3. Import IcePanel bloqué

**Description.** L'import d'un diagramme dans IcePanel par fichier JSON produisait une architecture incomplète ou une erreur de validation.

**Cause.** L'import d'IcePanel est prévu pour ses propres exports ; son format interne n'est pas documenté et ne tolère pas les modifications manuelles.

**Solution.** Abandon de l'import automatique : les diagrammes sont saisis à la main dans IcePanel en suivant `architecture-c4.md`. Les captures PNG de `docs/architecture/` servent de référence permanente, indépendamment de la période d'essai d'IcePanel.

**Règle retenue.** Garder une copie exportée (PNG) de tout diagramme réalisé dans un outil externe.

---

## 4. Convention `main` / `develop` au lieu de GitHub Flow

**Description.** Le dépôt avait été organisé avec une branche `develop` d'intégration et des branches `feature/<nom>`. La consigne impose le workflow **GitHub Flow**, sans branche `develop`. Une PR avait été mergée dans `main` et une autre dans `develop`, ce qui désynchronisait les deux branches.

**Cause.** Convention reprise d'un autre workflow (Git Flow) avant de relire la consigne.

**Solution.** Passage à GitHub Flow (PR #20) : `main` seule branche permanente, une branche courte par issue nommée `<type>/<n°>-<description>`, PR vers `main` avec `Closes #<n°>`. Suppression de `develop`. Documentation mise à jour (README, plan de release).

**Règle retenue.** Relire la consigne avant de fixer une convention d'équipe, et la documenter dans le README.

---

## 5. Documentation déjà mergée écrasée par une PR

**Description.** Après le merge de la PR #21 (architecture C4), plusieurs changements validés avant elle avaient disparu de `main` : la répartition du travail par module, la section GitHub Flow et les wireframes en images.

**Cause.** La branche de la PR #21 était partie d'une version ancienne de la documentation. Lors du merge, les conflits ont été résolus en gardant uniquement cette version.

**Solution.** PR de restauration (#23) qui combine les deux versions : les changements perdus sont remis, les ajouts de la PR #21 sont conservés.

**Règle retenue.** Toujours partir d'un `main` à jour (`git switch main` puis `git pull`) avant de créer une branche. En cas de conflit, garder le travail des deux versions. Le relecteur vérifie l'onglet « Files changed » : des suppressions dans un fichier que la PR n'est pas censée toucher sont un signal d'alerte.

---

## 6. Fournisseur d'identité : Zitadel imposé

**Description.** La conception initiale prévoyait une connexion par e-mail et mot de passe gérée par notre application, et Google OAuth2 en bonus. La consigne impose **Zitadel**.

**Cause.** Évolution de la consigne (version 2) après la rédaction des premières spécifications.

**Solution.**
- Frontend : flux OIDC avec PKCE ; l'utilisateur est redirigé vers Zitadel pour se connecter ou s'inscrire. Le choix client / créateur se fait dans notre application, avant la redirection.
- Backend : OAuth2 Resource Server. Spring Security vérifie la signature du token d'accès (clés publiques de Zitadel), puis le backend utilise son identifiant `sub` pour retrouver l'utilisateur.
- Aucun mot de passe n'est stocké chez nous : la colonne `users.password_hash` sera remplacée par l'identifiant Zitadel (issue #10). Wireframes de connexion et d'inscription mis à jour (issue #67).

**Règle retenue.** Ne jamais stocker de secret d'authentification quand un fournisseur d'identité peut s'en charger.

---

## 7. Version de Java et nom du package racine

**Description.** Le code utilisait Java 17 et le package `com.clicclap`, alors que la documentation d'architecture indiquait Temurin 25 et le package `be.heh.clicetclap`. La consigne demande des schémas cohérents avec le code réel.

**Cause.** Le code et la documentation avaient été écrits en parallèle, sans décision commune.

**Solution.** Décision du binôme (issue #24) : package `be.heh.clipclap` (domaine inversé de l'école) et Java 17, la version installée sur nos machines, prise en charge par Spring Boot 4 et par les images Docker utilisées. Renommage du package dans tout le code avec `git mv` (historique conservé), puis alignement de la documentation (PR #25).

**Règle retenue.** Fixer les choix structurants (package, version de Java) avant d'écrire du code, et les documenter au même endroit.

---

## 8. `main` cassé par une PR mergée sans CI

**Description.** Juste après le merge de la PR #56 (Docker et Render), la CI a échoué sur `main` : le test `ActuatorHealthIT` ne compilait pas.

**Cause.** La PR #56 a été mergée avant que la CI ne tourne dessus : le workflow GitHub Actions (PR #57) n'était pas encore dans `main` quand la branche avait été créée. Le test contenait trois erreurs : mauvais package pour `RestTestClient` (Spring Framework 7 le place dans `org.springframework.test.web.servlet.client`), annotation `@AutoConfigureRestTestClient` manquante, et une méthode d'assertion inexistante.

**Solution.** Correctif dans l'issue #61 (PR #62) : bon import, annotation ajoutée, `.expectStatus().isOk()`. Les 3 tests passent en local et en CI.

**Règle retenue.** Ne merger une PR qu'avec la CI verte, et activer sur `main` la règle « Require status checks to pass » pour que GitHub l'impose.

---

## 9. Dépôt dans OneDrive : fichiers verrouillés

**Description.** Plusieurs opérations échouaient sur des dossiers : suppression de branches Git (« Deletion of directory … failed »), `git worktree prune`, `./gradlew clean` (« Unable to delete directory build »). Un renommage de package a aussi été appliqué à moitié.

**Cause.** Le dépôt se trouve dans un dossier synchronisé par OneDrive. Pendant la synchronisation, OneDrive (et les outils de VS Code qui surveillent les fichiers) verrouillent des fichiers et des dossiers ; Windows empêche alors Git et Gradle de les supprimer.

**Solution.** Mettre la synchronisation OneDrive en pause pendant le travail. Les dossiers vides restants n'ont aucun effet sur le dépôt. Solution durable : cloner le dépôt hors de OneDrive (par exemple `C:\dev\clip-clap`) ; GitHub sert déjà de sauvegarde.

**Règle retenue.** Ne pas placer un dépôt Git ou un projet Gradle / Node dans un dossier synchronisé.

---

## 10. Ports 8080 et 5173 déjà occupés en local

**Description.** En testant les commandes du README, l'API ne répondait pas sur le port 8080 et la page servie sur le port 5173 n'était pas la nôtre.

**Cause.** Le port 8080 était utilisé par une redirection Kubernetes de Docker Desktop (`kubectl`), et le port 5173 par l'application Vite d'un autre projet.

**Solution.** Vite prend automatiquement le port suivant (5174). Le backend peut être lancé sur un autre port avec `./gradlew bootRun --args=--server.port=8081`. Ces cas sont documentés dans la section « Problèmes fréquents » du README.

**Complément (2026-11-11).** Le port 8080 a aussi été pris par un service Windows, « NI Application Web Server » (`ApplicationWebServer.exe`, installé avec un logiciel National Instruments). Son type de démarrage est **Automatique** : arrêté à la main, il reprend le port au redémarrage suivant. Pour s'en débarrasser durablement : `services.msc`, puis type de démarrage « Manuel ». Pour retrouver le processus qui occupe un port : `netstat -ano | findstr :8080`, puis le PID dans le Gestionnaire des tâches.

**Règle retenue.** Lire l'adresse affichée au démarrage plutôt que de supposer le port, et documenter les problèmes d'environnement rencontrés.

---

## 11. Endpoint Zitadel d'attribution de rôle déprécié

**Description.** La doc Zitadel propose deux endpoints pour attribuer un rôle de projet à un utilisateur : l'API de gestion v1 (`POST /management/v1/users/{userId}/grants`) et l'API v2 (`AuthorizationService.CreateAuthorization`). La référence officielle marque le v1 comme déprécié.

**Cause.** Évolution de l'API Zitadel : le v2 (ressources « Core ») remplace progressivement les endpoints v1 équivalents, sans que l'ancien ne soit retiré immédiatement.

**Solution.** Choix du v2 : `POST /zitadel.authorization.v2.AuthorizationService/CreateAuthorization`, avec le header `Connect-Protocol-Version: 1` et un corps `{ userId, projectId, organizationId, roleKeys }` (voir [`ZitadelRoleClient`](../backend/src/main/java/be/heh/clipclap/users/internal/ZitadelRoleClient.java), issue #11). Contrairement au v1, le v2 exige explicitement l'identifiant de l'organisation : ajout de la variable `ZITADEL_ORG_ID` en plus de `ZITADEL_SERVICE_TOKEN` et `ZITADEL_PROJECT_ID`.

**Règle retenue.** Vérifier la référence officielle d'un endpoint Zitadel avant de l'utiliser (section « deprecated ») plutôt que de se fier à un exemple trouvé ailleurs ; une évolution v1 → v2 change souvent les champs requis du corps de la requête.

---

## 12. Rôle et e-mail absents du profil OIDC côté React

**Description.** En testant la protection des routes (issue #16), un compte de test ayant pourtant le rôle `CREATOR` était systématiquement traité comme n'ayant aucun rôle : `ProtectedRoute` renvoyait toujours vers la galerie, même avec le bon compte. L'e-mail affiché dans la navigation était lui aussi absent.

**Cause.** `react-oidc-context` (via `oidc-client-ts`) ne décode par défaut que les claims minimales présentes dans l'ID token (`iss`, `sub`, `aud`, `exp`, `iat`, `sid`). Les claims étendues demandées par les scopes `profile`, `email` et `urn:zitadel:iam:org:projects:roles` ne sont disponibles qu'auprès de l'endpoint `userinfo` de Zitadel, que la librairie n'interroge que si l'option `loadUserInfo` est activée — elle vaut `false` par défaut et n'avait jamais été configurée.

**Solution.** Ajout de `loadUserInfo: true` dans `frontend/src/auth/oidcConfig.js` (issue #16) : après la connexion, `oidc-client-ts` appelle l'endpoint `userinfo` et fusionne le résultat dans `user.profile`, qui contient alors bien l'e-mail et le claim de rôles.

**Règle retenue.** Un scope accordé (visible dans `user.scope`) ne garantit pas que ses claims soient lisibles dans `user.profile` : avec `oidc-client-ts`, vérifier aussi `loadUserInfo`. Écrire le test du scénario « rôle correct » avant le premier essai manuel dans le navigateur aurait révélé le problème plus tôt.

---

## 13. `package-lock.json` régénéré sous Windows : build Linux de la CI cassé

**Description.** Sur la branche du profil créateur (#12), le job « Build frontend » de la CI échouait à `npm ci` : le binaire natif de `@rolldown` (moteur de build de Vite) pour Linux était introuvable, alors que tout fonctionnait sous Windows. Plus tard (11/11), un merge de `main` a retiré du lockfile, sans conflit signalé, les champs `"libc": ["glibc"]` / `["musl"]` des binaires Linux.

**Cause.** Le lockfile avait été régénéré par un `npm install` local sous Windows : npm n'y avait gardé que les binaires optionnels de la plateforme de la machine. La seconde fois, le npm local (10.9) avait réécrit le lockfile sans les champs `libc`, et Git a conservé cette suppression au merge.

**Solution.** Lockfile régénéré avec les binaires de toutes les plateformes (9e33168), puis, la seconde fois, lockfile repris tel quel de `main` (fe3b741) au lieu d'un `npm install`. Vérification systématique de la présence des binaires `@rolldown` Linux et Windows.

**Règle retenue.** Ne pas committer un `package-lock.json` réécrit par un `npm install` local sans lire son diff. En cas de conflit sur le lockfile, reprendre celui de `main` ; utiliser `npm ci`, qui ne le modifie pas.

---

## 14. Disque saturé par Docker, Docker Desktop planté

**Description.** Pendant la validation de l'image Docker (#60), le disque `C:` est tombé à 0 Mo libre : le build s'est arrêté et Docker Desktop a refusé de redémarrer. Les jours suivants, l'espace libre a encore fondu au fil des builds (jusqu'à environ 6,8 Go consommés par une construction sans cache), et une suite de tests est restée bloquée plus de dix minutes : Docker était arrêté et Testcontainers attendait sa base.

**Cause.** Images, cache de build Docker, téléchargements de Gradle et de npm dans les conteneurs, images de Testcontainers : tout s'accumule dans le disque virtuel de Docker Desktop, qui ne rétrécit pas tout seul. Voir aussi le problème 2.

**Solution.** Place libérée sur le disque, puis plus aucun build d'image en local : la CI construit et vérifie l'image (job « Build Docker image », #84). L'espace libre est contrôlé avant chaque build, avec un seuil d'alerte à 8 Go ; `docker system df` montre ce qui occupe la place.

**Règle retenue.** Laisser la CI construire les images ; en local, vérifier l'espace libre avant un build Docker ou une suite Testcontainers, et vérifier que Docker tourne avant d'accuser les tests.

---

## 15. Travail cru perdu : branche jamais poussée, ancien dossier ouvert

**Description.** Le travail de la galerie (#13) semblait avoir disparu : la branche `feat/13-catalog-galerie` était introuvable dans la session ouverte.

**Cause.** Les commits n'existaient que dans un seul clone local, jamais poussés sur GitHub, et la session de travail avait été ouverte dans un ancien dossier du dépôt (voir le problème 9), où cette branche n'existait pas.

**Solution.** Branche retrouvée dans `C:\dev\clip-clap` (commit 06b4fe5), puis poussée immédiatement.

**Règle retenue.** Pousser dès le premier commit (`git push -u`) et ouvrir aussitôt la PR en draft ; travailler dans un seul clone, `C:\dev\clip-clap`.

---

## 16. PR empilées : la CI ne tourne pas

**Description.** Pour avancer pendant les relectures, la PR des filtres (#88) a été créée vers la branche de la PR précédente (#86). Seul le contrôle des labels a tourné : ni tests backend ni build frontend.

**Cause.** Le workflow CI ne se déclenche que pour les PR vers `main` (`pull_request: branches: [main]`). Par ailleurs, changer la branche cible d'une PR ne relance pas la CI.

**Solution.** PR empilées dirigées vers `main`, avec en tête « À merger après #… » : tant que la PR parente n'est pas mergée, le diff contient aussi ses commits, puis il se réduit tout seul. Après un changement de cible, un nouveau push relance la CI. Les correctifs demandés en revue sont propagés vers le haut de la pile par des merges, sans rebase ni force push.

**Règle retenue.** Une PR empilée vise `main` et annonce son ordre de merge ; on la propage par merges.

---

## 17. E-mails de vérification Zitadel non reçus

**Description.** En testant l'inscription, l'e-mail de vérification envoyé par Zitadel n'arrivait jamais (boîte de réception, spams et promotions vérifiés). Aucun nouveau compte ne pouvait être finalisé : les scénarios 1 et 2 du plan de tests étaient bloqués (#96).

**Cause.** Envoi des e-mails de l'instance Zitadel : correction faite par l'administrateur de l'instance, détail à compléter par Gedeon (#96). Effet secondaire : le premier essai d'inscription a laissé un compte non vérifié, qui bloque encore son adresse (« Impossible de créer l'utilisateur » à l'étape du mot de passe).

**Solution.** En attendant la correction, comptes de test créés et vérifiés depuis la console Zitadel par l'administrateur. Test du 12/11 après la correction : avec une adresse neuve, le compte est créé et la vérification par e-mail fonctionne ; le compte non vérifié du premier essai reste à supprimer dans la console. Les scénarios 1 et 2 seront validés sur la version déployée.

**Règle retenue.** Tester le parcours d'inscription complet, jusqu'à la boîte mail, dès que l'authentification est branchée, et pas seulement la connexion avec des comptes existants. Un essai d'inscription raté peut laisser un compte non vérifié qui bloque l'adresse : le supprimer avant de retester avec la même adresse.

---

## 18. Compte local non créé si le rôle existe déjà dans Zitadel

**Description.** Connecté avec un compte créateur créé depuis la console Zitadel, « Mon profil » répondait « Aucun compte utilisateur associé à ce token ». Le même problème toucherait tous les comptes à la mise en ligne, la base étant neuve (#97).

**Cause.** Régression entre #73 et #74 : seul `GET /api/users/me` crée la ligne `users` d'un compte dont le token porte déjà un rôle. Le front l'appelait après la connexion (#73), mais cet appel a été remplacé par le seul `POST /api/users/me/role`, qui n'est utilisé qu'à l'inscription (#74).

**Solution.** `App.jsx` appelle `GET /api/users/me` une fois par utilisateur connecté, et les pages attendent la fin de l'appel pour ne pas interroger `creators` avant la création du compte (PR #99, mergée le 12/11 ; tests Vitest). Vérifié à la main sur une base locale vidée de ce compte.

**Complément (décembre 2026).** Le même message est revenu pour un compte dont le rôle était choisi dans Zitadel mais absent du token d'accès : `GET /api/users/me` répondait 200 sans créer le compte, puis les réservations renvoyaient 404 (#146). Corrigé par la PR #147 : à la création du compte, le rôle est lu dans userinfo quand le token ne le porte pas, avec un test de bout en bout jusqu'à la réservation.

**Règle retenue.** Avant de remplacer un appel, vérifier quels effets de bord en dépendaient ; tester aussi le cas « compte existant chez le fournisseur d'identité, base locale vide ».

---

## 19. `npm ci` lancé pendant que le serveur de dev tournait

**Description.** Un `npm ci` lancé dans `frontend` pendant que le serveur Vite tournait a échoué (`EPERM`) après avoir vidé presque tout `node_modules`. Le même jour, un changement de branche pendant que les serveurs tournaient a fait servir à Vite le front d'une autre branche que celle du backend en cours de test.

**Cause.** Sous Windows, un fichier natif chargé par un processus (ici le binaire `@rolldown` utilisé par Vite) ne peut pas être supprimé ; `npm ci` commence par effacer `node_modules`. Les serveurs de dev relisent les fichiers du dossier de travail, quelle que soit la branche.

**Solution.** Réinstallation avec `npm install`, qui garde les fichiers déjà en place, puis lockfile remis tel qu'il était (`npm install` l'avait réécrit, voir le problème 13).

**Règle retenue.** Tant que les serveurs locaux tournent : ni `npm ci`, ni `npm install`, ni changement de branche dans le dossier du projet. Pour travailler sur une autre branche, utiliser un `git worktree` temporaire, ou arrêter d'abord les serveurs.

---

## 20. Accents corrompus dans les scripts SQL sous Windows

**Description.** En relançant les tests backend en local sous Windows, `DemoDataIT` échouait : « Chloé Dubois » était mal décodé à l'insertion, et le test de réexécution du script créait un doublon. En CI (Linux), les mêmes tests passaient (#102).

**Cause.** `spring.sql.init.encoding` n'était pas défini : Spring Boot lisait `data.sql` et `demo-data.sql` (UTF-8, avec accents) avec l'encodage par défaut de la plateforme, `Cp1252` sous Windows avec Java 17, UTF-8 sous Linux. Le `ResourceDatabasePopulator` du test relisait lui aussi le script avec cet encodage. Le test avait été écrit et validé uniquement par la CI, sans être lancé en local sous Windows.

**Solution.** PR #103 : `spring.sql.init.encoding=UTF-8` dans `application.properties`, et encodage UTF-8 explicite sur le `ResourceDatabasePopulator` de `DemoDataIT`. Une base locale déjà remplie avec des noms mal décodés le reste (`ON CONFLICT DO NOTHING`) : la vider avant de relancer.

**Règle retenue.** Lancer aussi les tests en local sous Windows avant de pousser : la CI Linux ne voit pas les problèmes d'encodage. Toujours fixer explicitement l'encodage quand on lit un fichier texte.

---

## 21. Mauvaise URL du backend Render

**Description.** Après la séparation du frontend (Vercel) et du backend (Render, #112), les appels à l'API échouaient : `/actuator/health` et `/api/catalog/creators` renvoyaient une page Whitelabel 404, comme si aucune route n'existait. Le jar construit depuis `main` répondait pourtant 200 sur ces deux routes en local.

**Cause.** L'URL utilisée dans la configuration et la documentation, `clip-clap-api.onrender.com`, n'était pas celle de notre service : Render génère l'adresse à partir du nom du service, avec un suffixe (`clip-clap-l93o.onrender.com`). Les requêtes n'atteignaient donc pas notre backend.

**Solution.** URL corrigée partout (`https://clip-clap-l93o.onrender.com`) : variable `VITE_API_BASE_URL` sur Vercel, puis redéploiement ; README (#116).

**Règle retenue.** Copier l'URL d'un service depuis son tableau de bord (Render, Vercel), ne jamais la deviner à partir de son nom.

---

## 22. Variable Vercel nommée `VOTE_API_BASE_URL` au lieu de `VITE_API_BASE_URL`

**Description.** Sur le site Vercel, la galerie ne se chargeait pas, alors que l'API Render répondait. Aucune erreur CORS dans la console.

**Cause.** La variable avait été saisie sur Vercel sous le nom `VOTE_API_BASE_URL`. Vite n'expose au code que les variables préfixées par `VITE_` : elle était ignorée, `apiUrl` gardait des chemins relatifs, et le front appelait `/api/...` sur Vercel lui-même. La réécriture de `vercel.json` renvoyait alors `index.html` (réponse 200 en HTML au lieu du JSON attendu).

**Solution.** Variable renommée en `VITE_API_BASE_URL` sur Vercel, puis redéploiement : Vite fige les `VITE_*` au moment du build.

**Règle retenue.** Vérifier dans l'onglet Réseau des outils de développement vers quel hôte part la requête (Render et non Vercel). Après tout ajout ou changement d'une variable `VITE_*` sur Vercel, redéployer.

---

## 23. PR #150 mergée malgré une demande de changements

**Description.** La PR #150 (expiration automatique, #36) a été mergée le 05/12 alors que sa revue était encore en « Changes requested ». La correction demandée (faire aussi expirer les demandes dont le créneau a commencé, avec un test à horloge figée) est bien arrivée dans `main`, mais dans le commit de merge `7fbf61d` (« Merge branch 'main' into feat/36-expiration-demandes »), au milieu de la résolution des conflits avec #148 et #151, et non dans un commit dédié.

**Cause.** Les conflits entre #149, #150 et #151 obligeaient à merger `main` dans chaque PR avant son merge. La correction a été ajoutée pendant cette résolution, puis la PR a été mergée sans nouvelle revue : GitHub n'empêche pas le merge d'une PR dont la revue demande des changements, et une modification glissée dans un commit de merge n'apparaît pas comme un commit à relire.

**Solution.** Vérification après coup sur `main` : `findEnAttenteCreneauCommenceAvant` fait expirer les demandes dont le créneau a commencé, deux tests à horloge figée le couvrent (`creneauDejaCommence_expireAvant7Jours` et `creneauPasEncoreCommence_neLaTouchePas`), et la CI de `main` est verte. Aucun retour en arrière nécessaire ; règle rappelée au binôme.

**Règle retenue.** Pas de merge tant qu'une revue demande des changements : la correction est poussée, puis la PR est relue et approuvée formellement (« Approve »), comme convenu le 27/11 dans le plan de release. Une correction demandée en revue fait l'objet de son propre commit, jamais d'un commit de merge.

---

## 24. PR #155 mergée avant le tag demandé en revue

**Description.** La PR #155 (identification de l'utilisateur connecté via `UserApi`, #127) a été mergée par son auteur le 13/12, 45 secondes après l'approbation, sans attendre le tag `v0.2` demandé en revue. La revue approuvait le code, mais demandait de reporter #127 en v0.3 et de ne merger qu'après la livraison, pour ne pas changer six contrôleurs juste avant les tests sur le déploiement. Même schéma que le problème 23 : une condition posée en revue n'a pas été respectée avant le merge.

**Cause.** L'approbation (« Approve ») débloque le merge dans GitHub, même quand le texte de la revue pose une condition. Une condition écrite dans une revue approuvée n'empêche rien.

**Solution.** La CI de `main` est verte après le merge (`0acbb54`). Plutôt que de poser le tag sur le commit précédent, #155 est intégrée à la v0.2 : label `release:v0.2`, #127 cochée dans le plan de release, et les tests de livraison portent sur `main` avec ce changement.

**Règle retenue.** Une revue qui pose une condition avant le merge n'est pas une approbation : elle reste en commentaire, et l'« Approve » n'est donné qu'une fois la condition remplie. Celui qui merge relit la revue en entier, pas seulement son statut.

---

## Mises à jour du journal

| Date | Modification | Auteur |
|------|--------------|--------|
| 2026-10-12 | Création : problèmes 1, 3, 6 et 7 (première version) | Derouck Arredondo Francisco Homero |
| 2026-10-19 | Ajout des problèmes 2, 4, 5, 8, 9 et 10 ; corrections des problèmes 6 et 7 ; plan commun pour chaque entrée | Dassi Kouam Gedeon |
| 2026-10-29 | Ajout du problème 11 (endpoint Zitadel déprécié, issue #11) | Dassi Kouam Gedeon |
| 2026-11-09 | Ajout du problème 12 (`loadUserInfo`, issue #16) | Dassi Kouam Gedeon |
| 2026-11-12 | Ajout des problèmes 13 à 19 ; complément au problème 10 (service Windows sur le port 8080) | Derouck Arredondo Francisco Homero |
| 2026-11-16 | Problèmes 17 et 18 mis à jour (test d'inscription, merge de #99) ; ajout du problème 20 (encodage des scripts SQL, #102) | Derouck Arredondo Francisco Homero |
| 2026-11-17 | Ajout des problèmes 21 (mauvaise URL du backend Render) et 22 (variable Vercel `VOTE_API_BASE_URL`), #116 | Derouck Arredondo Francisco Homero |
| 2026-12-06 | Ajout du problème 23 (PR #150 mergée malgré une demande de changements) ; problèmes 21 et 22 ajoutés au tableau récapitulatif ; complément au problème 18 (#146, PR #147) | Derouck Arredondo Francisco Homero |
| 2026-12-13 | Ajout du problème 24 (PR #155 mergée avant le tag demandé en revue) | Derouck Arredondo Francisco Homero |
