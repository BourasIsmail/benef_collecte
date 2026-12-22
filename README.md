# Suivi des bénéficiaires – Entraide Nationale

Application web de saisie contrôlée et d'analyse des bénéficiaires, hébergée en local avec Docker.

| Couche | Technologie |
|---|---|
| Interface | Next.js 14 (React, TypeScript), FR / AR (RTL), polices embarquées (fonctionne hors ligne) |
| API | Java 21, Spring Boot 3.3, Spring Security (JWT en cookie HttpOnly), JPA, Flyway |
| Base | MySQL (utf8mb4), serveur externe ou conteneur local pour les tests |
| Déploiement | Docker Compose : `backend`, `frontend`, `backup` (+ `db` en mode test) |

## Démarrage

Deux modes, avec le même code :

- **Base MySQL externe (production, VM)** : c'est le mode par défaut de `docker-compose.yml`.
- **Base MySQL locale dans Docker (tests)** : avec `docker-compose.localdb.yml` en plus.

### Déploiement sur une VM avec une base MySQL externe

Prérequis : Docker avec le plugin Compose sur la VM, et un accès réseau de la VM vers le serveur MySQL (port 3306).

La base doit être **vide et dédiée** à l'application. Les tables sont créées automatiquement au premier démarrage (Flyway) ; si la base contient déjà d'autres tables, Flyway refuse de démarrer. L'utilisateur MySQL doit avoir tous les droits sur cette base (créer, modifier, indexer, clés étrangères).

```bash
git clone https://github.com/BourasIsmail/benef_collecte.git
cd benef_collecte
cp .env.example .env
```

Dans `.env`, renseigner la base et les secrets (les mots de passe ne vont jamais dans le dépôt) :

```ini
DB_HOST=<IP du serveur MySQL>
DB_PORT=3306
DB_NAME=<nom de la base>
DB_USER=<utilisateur MySQL>
DB_PASSWORD=<mot de passe MySQL>
# DB_PARAMS=useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true   (valeur par défaut)

APP_JWT_SECRET=<au moins 32 caractères : openssl rand -base64 48>
APP_DEFAULT_PASSWORD=Entraide@2026
WEB_PORT=3000
```

```bash
docker compose up -d --build
docker compose logs -f backend      # attendre « Comptes créés au premier démarrage »
```

L'application est alors disponible sur `http://<IP de la VM>:3000` (`WEB_PORT=80` pour utiliser le port 80). Seul le frontend est exposé : l'API n'est joignable que depuis le réseau Docker.

### Test avec une base MySQL locale dans Docker

```bash
cp .env.example .env     # renseigner DB_PASSWORD, MYSQL_ROOT_PASSWORD, APP_JWT_SECRET ; ne pas définir DB_HOST / DB_NAME / DB_USER
docker compose -f docker-compose.yml -f docker-compose.localdb.yml up -d --build
```

L'application est disponible sur http://localhost:3000. Pour repartir d'une base locale vierge : `docker compose -f docker-compose.yml -f docker-compose.localdb.yml down -v` (⚠ efface la base locale).

### Comptes créés au premier démarrage (une seule fois)

| Rôle | E-mail | Droits |
|---|---|---|
| `ADMIN` (un seul) | `admin@entraide.ma` | Tout : bénéficiaires, **associations et établissements de toutes les provinces (ajout, modification, suppression, archivage)**, utilisateurs, journal d'audit |
| `PROVINCE` (82) | `<province>@entraide.ma`, ex. `taza@entraide.ma`, `agadir-ida-outanane@entraide.ma` | **CRUD complet sur les bénéficiaires** de sa province. **Consultation seule** des associations et des établissements |
| `REGIONAL` (12) | `region.<région>@entraide.ma`, ex. `region.fes-meknes@entraide.ma` | **Lecture seule** et statistiques de sa région |
| `ADMIN_EPS` / `ADMIN_CAPE` | `admin.eps@entraide.ma`, `admin.cape@entraide.ma` | Administrateur **national d'un périmètre** : EPS = toutes les catégories sauf CAPE, CAPE = la catégorie CAPE seule. Gère associations, établissements et bénéficiaires de son périmètre. `ADMIN_EPS` gère aussi le catalogue programmes/prestations. Pas d'accès aux utilisateurs, au journal ni au gel de la saisie. Les comptes CAPE ne voient ni programmes ni prestations ; les comptes EPS ne voient ni le suivi CAPE ni les fiches CAPE |
| `PROVINCE_EPS` / `PROVINCE_CAPE` | `PROVINCE_CAPE` : comptes provisionnés (voir plus bas) | Comme `PROVINCE`, limité au périmètre EPS ou CAPE. `PROVINCE_CAPE` crée, modifie et supprime aussi les associations et établissements (CAPE) de sa province, tant que la saisie provinciale est ouverte |

Tous les comptes reçoivent le mot de passe `APP_DEFAULT_PASSWORD` et **doivent le changer à la première connexion** (l'API refuse tout autre appel tant que ce n'est pas fait). Règle : 12 caractères minimum (tous les comptes, admins compris), majuscule, minuscule, chiffre et caractère spécial ; refus des mots de passe prévisibles (mots courants comme « Entraide2026! », suites 1234/abcd, répétitions, nom de la province, éléments de l'e‑mail) ; différent du mot de passe actuel et du défaut ; 5 échecs de connexion = compte verrouillé 15 min ; changement obligatoire tous les 6 mois.
L'administrateur peut réinitialiser un mot de passe (retour au défaut + changement obligatoire) ou désactiver un compte depuis l'écran *Utilisateurs*.

La liste exacte des comptes est visible dans l'écran *Utilisateurs* (admin).

### Données de référence (depuis les Excel)
Chargées au premier démarrage (`backend/src/main/resources/seed/*.json`) :
- **12 régions, 82 provinces** (fichier des bénéficiaires 2025-2026, + Aousserd) ;
- **7 catégories, 1 011 associations et 1 061 établissements** : 1 052 établissements du fichier `base_EPS_2026` et 9 ajoutés à la main (hors feuilles, voir `etablissements.json`, licences 11/514, 13/787, 19/1155, 19/1158, 11/476, 17/1094, 14/956, 09/08, 21/1221) : chaque feuille Excel est une catégorie (le nom de la feuille sans « 2026 »), chaque ligne un établissement rattaché à une association ; la province de l'établissement est celle de son association. Les lignes de total sont ignorées. RIB, comptes bancaires, montants et noms des présidents ne sont **pas** repris.

Les bénéficiaires ne sont **pas** importés : l'application démarre sans bénéficiaire.
À relire : noms arabes des provinces et rattachements aux régions (proposés par nous). Aousserd est confirmée (82 provinces).

> **Mise à jour depuis une version précédente** : le schéma et les données de référence ont changé (établissements, 9 établissements ajoutés). Elles ne se chargent qu'au premier démarrage : pour repartir d'une base propre, videz la base (ou supprimez toutes ses tables), puis `docker compose up -d --build`.

## Fonctionnement

### Anti-doublons (sans CIN)
Clé = `tri(nom FR, prénom FR normalisés) | date de naissance`. La normalisation ignore accents, ponctuation, `EL/AL` initial, lettres doublées et variantes courantes (MOHAMMED / MOUHAMED / MHAMED…). Le tri rend la clé insensible à l'inversion nom/prénom.
- **Pendant la saisie** : contrôle en direct (`POST /api/beneficiaries/check`) : doublon exact, jour/mois inversés, année voisine, nom très proche à la même date.
- **Doublon exact** : l'enregistrement est refusé (`409 DUPLICATE`) sauf confirmation explicite (homonyme, jumeau), tracée dans le journal.
- Un doublon situé **hors de votre périmètre** est signalé sans révéler son contenu.
- Le CIN est facultatif, mais unique et au format `AB123456` quand il est saisi.

### Associations, établissements et catégories
- Une **association** appartient à **une province** ; le même nom dans une autre province est **une autre association** (unicité = province + nom). Elle peut avoir **plusieurs établissements**.
- Un **établissement** appartient à une association (donc à sa province) et porte **la catégorie (la cible)**, à choix unique, parmi les 7 feuilles de l'Excel : femmes en situation difficile, personnes âgées, complexes, personnes en situation difficile, personnes en situation de handicap, « دور الطالب و الطالبة » (scolarisation), enfants en situation difficile. Il a aussi un type et un numéro de licence (facultatifs).
- Un **bénéficiaire** appartient à **un établissement** : à la saisie on choisit d'abord l'association (liste filtrable), puis l'établissement de cette association.
- Seul l'administrateur modifie associations et établissements. Une association qui a des établissements, ou un établissement qui a des bénéficiaires, ne peut pas être supprimé : l'établissement s'archive et se réactive.

### Statistiques
Tableau de bord filtré par périmètre : totaux, filles/garçons, par province ou par établissement, tranches d'âge (0–5, 6–12, 13–17, 18–59, 60+), **bénéficiaires par catégorie** (la catégorie est celle de l'établissement du bénéficiaire), établissements par catégorie, dernières fiches.

### Tableaux : filtres et pagination
Tous les tableaux (bénéficiaires, associations, établissements, utilisateurs, journal d'audit) ont une pagination (10, 20, 50 ou 100 lignes par page, première / précédente / suivante / dernière) et des filtres avec un bouton « Réinitialiser les filtres » : recherche, province, catégorie, association, établissement, sexe, rôle, état, action, utilisateur et période selon l'écran. Bénéficiaires et journal sont paginés côté serveur ; les autres listes, bornées (~1 000 lignes), côté navigateur.

### Export
**CSV** : UTF-8 avec BOM (ouvre l'arabe correctement dans Excel), limité au périmètre, journalisé, protégé contre l'injection de formules.

**PDF** (bouton « Exporter (PDF) » de la liste des bénéficiaires, `GET /api/beneficiaries/export.pdf`) : tous les bénéficiaires qui correspondent aux filtres, sur toutes les pages (pas seulement la page affichée), dans le périmètre de l'utilisateur.
- Haut de page : logo, puis « Les bénéficiaires de la province : X » en français et en arabe, la région, la date d'édition, l'utilisateur et les totaux.
- Tableau (A4 paysage) : N°, nom et prénom (FR), nom en arabe, **CIN (« Aucun » s'il n'existe pas)**, naissance, sexe ; en-têtes répétés sur chaque page.
- Regroupement **par association puis par établissement** (bandes colorées avec les effectifs) ; une bande n'est jamais seule en bas de page. Quand le résultat couvre plusieurs provinces (admin ou compte régional sans filtre de province), le titre devient « Les bénéficiaires — toutes les provinces » (ou « de la région : X ») et une bande « Province » s'ajoute.
- Bas de la dernière page : « Fait à … le … » et « Le responsable de la province » avec un cadre de signature. Pied de page : « Page n / N ».
- Texte bilingue français / arabe. Les polices (Manrope et Noto Sans Arabic, licence SIL OFL) sont intégrées au fichier : l'arabe s'affiche pareil sur tous les postes. Chaque export est enregistré dans le journal d'audit (`EXPORT_PDF`).

## Suivi des bénéficiaires CAPE

Les bénéficiaires d'un établissement de catégorie CAPE disposent d'un dossier de **suivi** (bouton « Suivi ») avec six rubriques, chacune pouvant contenir plusieurs entrées datées, sans champ obligatoire : Médical, Social (violence), Judiciaire, Scolaire, Accompagnement, Besoins exprimés.

- Lecture : tout utilisateur voyant le bénéficiaire (y compris les comptes régionaux, en lecture seule). Écriture : ADMIN et PROVINCE (bloquée si la saisie provinciale est gelée).
- Pièces jointes (rubriques Médical, Judiciaire, Scolaire) : PDF, JPEG ou PNG, 10 Mo max, 5 fichiers par entrée. Le type est vérifié sur le contenu ; le fichier est stocké sous un nom aléatoire dans `APP_FILES_DIR` (`/data/files`, volume Docker `app_files`) ; les téléchargements sont journalisés.
- Les sauvegardes (`scripts/backup.sh`) archivent aussi les fichiers (`fichiers-<date>.tar.gz`).
- **Reverse proxy** : l'envoi de fichiers exige `client_max_body_size 12m;` dans nginx de la VM (les deux blocs `server`) et sur la passerelle, sinon la limite par défaut de 1 Mo bloque les envois.

## Historique des affectations

Chaque changement d'établissement d'un bénéficiaire est conservé (table `beneficiary_assignments`) : établissement, catégorie, dates d'entrée et de sortie, et copie de la fiche telle qu'elle était au départ (visible dans « Historique des affectations » sur la fiche du bénéficiaire). Quand un bénéficiaire quitte un centre CAPE, la date de sortie de la fiche conservée est renseignée automatiquement. Le transfert vers une autre province est réservé à l'administrateur. Le suivi CAPE d'un bénéficiaire qui a quitté un centre CAPE reste consultable en lecture seule.

## Programmes, prestations, subventions et audits des établissements

- **Programmes / prestations** : catalogue géré par l'administrateur (menu « Programmes »). Un programme dépend d'une catégorie, une prestation d'un programme. Un établissement peut avoir plusieurs programmes de sa catégorie et, pour chacun, plusieurs prestations (cases à cocher dans le formulaire de l'établissement, réservé à l'administrateur). Un élément utilisé se désactive au lieu de se supprimer.
- **Subventions** : une par établissement et par année (année + montant en DH).
- **Audits** : plusieurs par établissement, avec une recommandation et des pièces jointes (PDF, JPEG, PNG, 10 Mo, 5 par audit ; même stockage et mêmes sauvegardes que le suivi CAPE).
- Subventions et audits : lecture pour tout le périmètre (les régions en lecture seule) ; saisie par l'administrateur et par la province de l'établissement (bloquée si la saisie provinciale est gelée). Ils s'ouvrent depuis le nom de l'établissement dans la liste.

## Comptes CAPE provinciaux (provisionnement ponctuel)

Les comptes par province ne sont plus générés automatiquement (seuls `admin@`, `admin.eps@` et `admin.cape@` existent par défaut). Les comptes `PROVINCE_CAPE` se créent depuis un CSV **hors dépôt** (adresses personnelles), lignes `email;code-province` :

```bash
mkdir -p provision && cp cape-coordinators.csv provision/     # fichier fourni séparément
# dans .env :
#   APP_PROVISION_CAPE_FILE=/data/provision/cape-coordinators.csv
#   APP_PROVISION_PURGE=true        # supprime TOUS les comptes sauf ADMIN / ADMIN_EPS / ADMIN_CAPE (irréversible : sauvegarde d'abord)
docker compose up -d --build backend
```

Les comptes créés reçoivent `APP_DEFAULT_PASSWORD` et doivent le changer à la première connexion. Retirez ensuite les deux variables du `.env` (sans `PURGE`, le fichier ne fait que créer les comptes manquants).

## Sécurité
- Cookie de session `HttpOnly`, `SameSite=Strict` (`Secure` si `APP_COOKIE_SECURE=true`, à activer dès que le site est servi en HTTPS). Pas de CSRF classique : API JSON uniquement, cookie `SameSite=Strict`.
- Chaque requête est filtrée **côté serveur** par périmètre (province / région) ; un compte désactivé ou réinitialisé est effectif immédiatement.
- Verrouillage de 15 minutes après 5 échecs de connexion ; message d'erreur identique pour tous les cas.
- Mots de passe hachés avec BCrypt (coût 11). Aucun secret dans le code : tout vient de `.env`.
- Journal d'audit (connexions, saisies, modifications, exports, gestion des comptes) consultable par l'admin.
- Suppression logique des bénéficiaires (statut `ARCHIVE`) : rien n'est effacé physiquement.
- **À faire avant la mise en production** : changer tous les secrets de `.env`, servir le site en HTTPS (reverse proxy du réseau local), restreindre l'accès réseau au serveur.

## Sauvegardes
Le service `backup` se connecte à la base (`DB_HOST`…) et produit chaque nuit à 02:00 un `mysqldump` compressé dans `./backups` (14 jours conservés, `BACKUP_KEEP_DAYS`). Si l'équipe qui gère le serveur MySQL sauvegarde déjà cette base, vous pouvez arrêter ce service (`docker compose stop backup`). Sauvegarde immédiate :

```bash
docker compose exec backup bash /backup.sh once
```

Restauration :

```bash
gunzip -c backups/entraide-AAAAMMJJ-HHMMSS.sql.gz | mysql -h <DB_HOST> -u <DB_USER> -p <DB_NAME>
```

Copiez régulièrement `./backups` hors du serveur.

## API (résumé)
`POST /api/auth/login|logout|change-password`, `GET /api/auth/me`, `GET /api/ref`, `GET /api/associations` + `POST|PUT|DELETE` (admin), `GET /api/etablissements` + `POST|PUT|DELETE` + `POST /{id}/archive|unarchive` (admin), `GET|POST|PUT|DELETE /api/beneficiaries`, `POST /api/beneficiaries/check`, `GET /api/beneficiaries/export.csv`, `GET /api/stats`, `GET /api/users` + `POST /{id}/reset-password` + `PUT /{id}/enabled` (admin), `GET /api/audit` (admin).

## Développement local
```bash
# base de données de test
docker run -d --name edb -e MYSQL_ROOT_PASSWORD=root -e MYSQL_DATABASE=entraide -e MYSQL_USER=entraide -e MYSQL_PASSWORD=dbpass -p 3307:3306 mysql:8.4 --character-set-server=utf8mb4

# API
cd backend
DB_URL='jdbc:mysql://127.0.0.1:3307/entraide?useUnicode=true&characterEncoding=utf8&serverTimezone=Africa/Casablanca' DB_PASSWORD=dbpass \
APP_JWT_SECRET=$(openssl rand -base64 48) APP_DEFAULT_PASSWORD='Entraide@2026' mvn spring-boot:run

# interface (proxifie /api vers localhost:8080)
cd frontend && npm install && npm run dev
```
Tests unitaires : `cd backend && mvn test`.

## Hors périmètre de cette version
Fusion des doublons par l'admin, import de bénéficiaires existants, création de comptes depuis l'interface, gestion de la liste des catégories depuis l'interface (table prête), fusion d'associations homonymes, notifications.

## Notes d'exploitation
- **Fuseau horaire** : l'URL JDBC `serverTimezone=UTC` est compatible. Vérifié : les dates de naissance ne bougent pas ; la date/heure d'enregistrement est stockée en heure du Maroc (le conteneur tourne en `Africa/Casablanca`), telle qu'affichée dans le journal d'audit.
- **Utilisateurs et Journal** : ces deux écrans (et les API correspondantes) sont réservés à l'administrateur. Les comptes province et région ne les voient pas.
- **Connexion à la base** : en cas d'échec au démarrage, `docker compose logs backend` indique la cause (réseau, identifiants, base non vide, droits insuffisants).

### Gel de la saisie des provinces

L'administrateur peut suspendre toute saisie des comptes provinciaux (page *Comptes* → « Suspendre la saisie ») : ils passent en lecture seule (consultation et exports restent possibles) jusqu'à la réactivation. Réglage stocké dans `app_settings` (migration `V2__app_settings.sql`, appliquée automatiquement au démarrage) ; chaque changement est inscrit au journal (`ENTRY_FROZEN` / `ENTRY_UNFROZEN`).

### Fiche détaillée (enfants en situation difficile, scolarisation, complexes)

Pour les bénéficiaires dont l'établissement relève de ces trois catégories, le formulaire affiche une fiche détaillée : identité complémentaire (lieu de naissance, date d'admission), situation administrative et sociale (RNP, RSU, situation sociale, jugement d'abandon, liens familiaux, handicap), parcours scolaire et besoins, insertion, sortie de l'établissement. Obligatoires : date d'admission, situation sociale, jugement d'abandon, situation du bénéficiaire, et type + degré de handicap si handicap. Stockée en JSON dans `beneficiaires.fiche` (migration `V3__fiche_detaillee.sql`) ; ignorée pour les autres catégories. Les listes de choix sont dans `Fiche.java` (serveur) et `frontend/src/lib/fiche.ts`.

### Anomalies (fiches incomplètes)

Le tableau de bord affiche une carte « Anomalies » : bénéficiaires des catégories à fiche détaillée dont un champ obligatoire de la fiche manque (fiche non remplie, date d'admission, situation sociale, jugement d'abandon, situation du bénéficiaire, type/degré de handicap), avec le détail par champ, les 8 premiers cas et un lien vers la liste complète (`/anomalies`, filtrable, paginée). Périmètre respecté selon le compte ; le bouton « Corriger » ouvre la fiche pour les comptes qui peuvent saisir. API : `GET /api/anomalies?limit=`.

#### Champs conditionnels de la fiche

- Situation sociale *abandonné(e)* → « jugement d'abandon » obligatoire ; *orphelin(e)* → « type d'orphelinat » obligatoire (père / mère / deux parents) ; *en situation difficile* → ni l'un ni l'autre.
- Handicap *oui* → type et degré obligatoires, précisions facultatives.
- Les « besoins du bénéficiaire » dépendent de sa situation (sans activité, scolarisé, activité professionnelle, formation) ; changer de situation retire les besoins qui ne s'y appliquent plus.
- Soutien à l'insertion *oui* → « nature de l'aide » obligatoire (matérielle / en nature).
- Les valeurs devenues sans objet sont effacées à l'enregistrement (côté serveur aussi).
- « Détails » du handicap : liste fermée pour *sensorielle* (auditif, visuel) et *mentale* (retard mental, autisme, trisomie 21) ; texte libre pour *motrice* et *composée*. Une ancienne valeur hors liste est ignorée à l'enregistrement.

### Catégorie CAPE (centres d'accompagnement et de protection de l'enfance)

Catégorie `cape` ajoutée par la migration `V4__categorie_cape.sql` (elle n'est volontairement pas dans `seed/categories.json`). Ses bénéficiaires ont une **fiche CAPE** (JSON dans `beneficiaires.fiche`, record `FicheCape`) : identité et pièce d'identité (numéro de dossier, alias, nationalité, lieu de naissance, adresse, type de pièce), situation et prise en charge (visites à domicile, date d'accueil/sortie, difficulté, scolaire, familiale, témoignage), santé et comportement, situation sociale et professionnelle (revenu, couverture), famille et tuteur.
Obligatoires : numéro de dossier, nationalité, visites à domicile, date d'accueil, situations de difficulté / scolaire / familiale / professionnelle, description physique ; « autre situation familiale » à préciser si choisie ; numéro de pièce si le type n'est pas « sans » (un CIN est saisi dans le champ CIN unique de la fiche principale, les autres numéros sont stockés dans la fiche). Les anomalies du tableau de bord couvrent aussi cette fiche. Les sous-dossiers de suivi (médical, judiciaire, etc.) ne sont pas encore développés.

## Personnel des établissements et intégration SUIVI RH

Page **Structures → Personnel** : agents de l'Entraide Nationale (sélectionnés dans SUIVI RH, identité en lecture seule) et personnel externe (formulaire : identité, formation, affectation). Droits : comme les bénéficiaires (régions en lecture seule, gel de la saisie pour les provinces, périmètre EPS/CAPE respecté ; les comptes CAPE ne voient pas programme/prestation).

**Responsable du centre** : dans le formulaire d'un établissement, la liste propose le personnel déjà affecté et les agents de la province issus de SUIVI RH ; l'agent choisi est importé, affecté à l'établissement et désigné responsable dans la même transaction (tout est annulé en cas d'erreur ; un agent déjà affecté à un autre établissement est refusé). Si SUIVI RH est indisponible, le champ reste facultatif.

L'API SUIVI RH (lecture seule, interne) est appelée **uniquement par le backend** ; configuration dans `.env` (jamais dans Git) :

| Variable | Rôle |
|---|---|
| `SUIVIRH_BASE_URL` | URL **interne** sans chemin (pas le domaine public, protégé par Cloudflare), port compris. Actuellement `http://172.16.20.233:8002` (ancienne adresse : `http://172.16.20.90`) ; l'application ajoute `/api/internal/v1` |
| `SUIVIRH_AUTH` | `hmac` (recommandé) ou `token` |
| `SUIVIRH_SECRET` / `SUIVIRH_TOKEN` | clé HMAC ou jeton statique selon la méthode |
| `SUIVIRH_CACHE_TTL` | durée du cache, `PT5M` par défaut (limite SUIVI RH : 120 requêtes/min) |

L'adresse IP du serveur de l'application doit être autorisée par l'administrateur de SUIVI RH, et son horloge synchronisée (NTP, tolérance 60 s). Test depuis la VM :
`curl -s -o /dev/null -w "%{http_code}\n" -H "Accept: application/json" -H "X-Internal-Secret: $SUIVIRH_TOKEN" http://<hôte-interne>/api/internal/v1/provinces` → `200`.

## Données géographiques des communes

`backend/src/main/resources/seed/communes-geo.json` contient le contour de 1 521 communes (arrondissements regroupés pour Tanger, Fès et Marrakech), simplifié à ~4 m.
Source : © contributeurs OpenStreetMap (licence ODbL), via le jeu de données public `zkousama/morocco-communes` (codes HCP). Les contours sont donc soumis à la licence ODbL :
mention de la source obligatoire, et toute base dérivée qui les redistribue doit rester sous ODbL. 2 communes n’ont pas de contour (Sidi Mohamed Benmansour : absent d’OpenStreetMap ; Tikiouine : absente des communes HCP) : leur position n’est pas contrôlée. Les codes HCP manquants ou en doublon du fichier Excel ont été rétablis par rapprochement des noms (arabe/français) au sein de la province HCP.
