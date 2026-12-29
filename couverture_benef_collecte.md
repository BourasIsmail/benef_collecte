# Couverture du SI de l'Entraide Nationale par la plateforme « Suivi des bénéficiaires » (benef_collecte)

*Rapport établi à partir du code source de la branche `main` du dépôt (dernier commit : « Fiche CAPE : handicap oui/non et type de handicap »). Aucun fichier du projet n'a été modifié ; seuls ce rapport et le dossier `captures_benef_collecte/` ont été ajoutés.*

**Conventions de lecture**

- Statuts : **RÉALISÉ** (de bout en bout), **PARTIEL** (précisé), **ABSENT**, **À CONFIRMER**.
- Les chemins de preuve sont relatifs à la racine du dépôt. Pour alléger, trois préfixes sont utilisés :
  - `BE/` = `backend/src/main/java/ma/entraide/suivi/`
  - `DB/` = `backend/src/main/resources/db/migration/`
  - `FE/` = `frontend/src/`
- Aucune donnée personnelle, aucun mot de passe, aucune clé ni adresse de serveur n'est recopié ici.

---

## 1. Fiche du projet

| Rubrique | Contenu | Preuve |
|---|---|---|
| Nom | « Suivi des bénéficiaires – Entraide Nationale » | `README.md` |
| Objectif | Remplacer un fichier Excel d'environ 112 000 lignes (saisie libre, doublons, CIN absents) par une application qui **contrôle la saisie** des bénéficiaires et permet de les analyser par région, province, association et catégorie. | `docs/PRD.md` §1 |
| Utilisateurs et rôles | 8 rôles : administrateur national (`ADMIN`), administrateur EPS, administrateur CAPE, responsable de province (tous domaines, EPS seul, CAPE seul, ou CAPE + EPS combiné), compte régional en lecture seule. Chaque compte est limité à sa province ou à sa région, et à un domaine (EPS, CAPE ou les deux). | `BE/domain/Role.java`, `BE/service/Scope.java` |
| Technologies | Interface Next.js 14 (React/TypeScript), français et arabe (droite-à-gauche). API Java 21 / Spring Boot 3.3 avec Spring Security (jeton JWT en cookie sécurisé), JPA, Flyway. Base MySQL. Déploiement par Docker Compose (services backend, frontend, sauvegarde). Cartographie MapLibre. | `README.md`, `docker-compose.yml`, `frontend/package.json` |
| Modules principaux | Bénéficiaires (anti-doublons, fiches détaillées, export CSV/PDF) · Suivi des bénéficiaires CAPE (médical, social, judiciaire, scolaire, contact, orientation, prestations) · Orientations reçues · Associations et établissements (avec carte, communes, programmes, prestations, subventions, audits) · Personnel des établissements (avec import depuis SUIVI RH) · Catalogue programmes/prestations · Anomalies de fiches · Tableau de bord · Comptes et journal d'audit. | `BE/web/*.java`, `FE/app/(app)/*` |
| État apparent | **En production ou pré-production, à confirmer.** Preuves de maturité : 19 migrations de base de données, sauvegarde nocturne automatisée, mécanisme de création de comptes pour les provinces (`AccountProvisioner`), mots de passe par défaut à changer, consigne « À faire avant la mise en production : changer tous les secrets, servir en HTTPS ». Le code seul ne dit pas si le service est réellement ouvert aux utilisateurs. | `README.md`, `DB/V1…V19`, `scripts/backup.sh`, `BE/seed/AccountProvisioner.java` |
| Tests | 22 tests unitaires (génération du PDF, services, client SUIVI RH). Pas de chaîne d'intégration continue dans le dépôt. | `backend/src/test/…` |

**Périmètre réel de la plateforme (à retenir pour la suite)** : l'application est un **registre de bénéficiaires hébergés ou suivis dans des établissements** (EPS = établissements de protection sociale, et centres CAPE), avec le référentiel des associations et des établissements. Elle n'est **pas** un outil de gestion de dossiers de demandes (guichet, signalements, instruction), ni de stocks, ni de présences au jour le jour.

---

## 2. Synthèse MP1 à MP8

| MP | Intitulé | Couverture | Explication |
|---|---|---|---|
| MP1 | Accueil, écoute, orientation (CAS, EMF) | **Partiel (faible)** | Seule l'orientation d'un bénéficiaire CAPE vers un établissement (interne, avec réponse) ou une structure externe est tracée. Pas de gestion de la demande, de l'écoute, de la médiation, de l'AMO ni de relance. |
| MP2 | Mise à l'abri et urgence (SAMU social) | **Aucun** | Aucune tournée, intervention, place disponible ni nuitée dans le code. |
| MP3 | Protection de l'enfance (SIIPE, CAPE, UPE, crèches) | **Partiel (moyen)** | Dossier CAPE riche (fiche, suivi médical/social/judiciaire/scolaire, orientation, prestations, sortie), accès réservé par rôle et par province. Pas de signalement, de retour du partenaire externe, de clôture formelle, de crèches ni de lien SIIPE. |
| MP4 | Aide spéciale aux enfants en établissement (EPS, ANSS) | **Partiel (très faible)** | Les enfants sont enregistrés avec une fiche (dont jugement d'abandon, oui/non). Aucune démarche ANSS : transmission, dépôt, récépissé, décision, réclamation. |
| MP5 | Handicap (COAPH) | **Partiel (faible)** | Établissements « handicap » et champs de handicap dans les fiches. Aucune aide technique, aucun stock, aucune chaîne demande → décision → remise. |
| MP6 | Formation et insertion (CEF, E-Formation) | **Aucun** (traces éparses) | Quelques champs de situation (formation, diplômes, soutien à l'insertion) dans les fiches EPS ; aucun parcours de formation, d'assiduité, de certification ni d'enquête d'insertion. |
| MP7 | Établissements de protection sociale | **Fort sur le référentiel, partiel sur le pilotage** | Référentiel complet et géolocalisé avec responsable, personnel, programmes, subventions et audits. Manquent : capacité autorisée, taux d'occupation, flux d'admissions/sorties agrégés, demandes en attente, fermetures datées. |
| MP8 | Partenariats, conventions et subventions | **Partiel (faible)** | Associations (nom et province uniquement) et une subvention annuelle par établissement. Pas de convention, d'engagement, de versement ni de justificatif ; rien sur eWorld ou l'ONCF. |

---

## 3. Détail par macro-processus

> MP2 et MP6 ne sont pas détaillés en tableau : le code ne contient aucune fonctionnalité correspondante (voir plus bas, brièvement). MP1, MP3, MP4, MP5, MP7 et MP8 sont détaillés.

### MP1 — Accueil, écoute et orientation sociale (CAS, EMF)

**a. Besoins et statuts**

| Besoin | Statut | Fonctionnalité existante | Fichier preuve |
|---|---|---|---|
| Évaluation de la demande | ABSENT | Aucune notion de demande ou de dossier d'accueil : le point d'entrée est la fiche du bénéficiaire déjà admis. | `BE/domain/Beneficiary.java`, `DB/V1__schema.sql` |
| Soutien et médiation | ABSENT | Aucun suivi d'entretien ou de médiation. La rubrique « Accompagnement / Contact » ne conserve que les coordonnées d'un accompagnant. | `BE/service/SuiviType.java` (type `ACCOMPAGNEMENT`) |
| Orientation | PARTIEL | Orientation d'un bénéficiaire **CAPE** : vers un établissement actif de la même province (« interne ») ou vers une structure libre (« externe »), avec date et motif. Non disponible pour les autres catégories. | `BE/service/SuiviType.java`, `BE/service/SuiviService.java` (méthode `orientation`), `FE/app/(app)/beneficiaries/[id]/suivi/page.tsx` |
| Aide à l'inscription AMO | PARTIEL | Seule la **couverture sociale** (AMO Tadamon, CNSS, CNOPS, mutuelle, sans) est enregistrée dans la fiche CAPE, et « AMO » est un besoin cochable dans la fiche EPS. Aucun suivi de l'aide à l'inscription elle-même. | `BE/service/FicheCape.java` (`COUVERTURES`), `BE/service/Fiche.java` (`BESOINS_PAR_SITUATION`) |
| Transmission du dossier | PARTIEL | Pour une orientation interne, l'établissement destinataire voit la fiche CAPE du bénéficiaire tant que la réponse est en attente. Pas de transmission vers une structure externe. | `BE/service/OrientationService.java` (méthode `inbox`) |
| Structure destinataire | RÉALISÉ | Établissement choisi dans une liste (interne) ou texte libre (externe). | `BE/service/SuiviService.java` |
| Date de réponse | PARTIEL | Date de décision et auteur enregistrés pour les orientations **internes** uniquement. Pas de réponse pour les orientations externes. | `BE/service/OrientationService.java` (`dateDecision`, `decisionPar`) |
| Prestation reçue | PARTIEL | Rubrique « Prestations » du suivi CAPE : établissement, programme, prestation, date de début (liste du catalogue). Réservé aux centres CAPE. | `BE/service/SuiviService.java` (méthode `prestation`) |
| Relance des demandes sans suite | ABSENT | La boîte « Orientations reçues » se filtre sur « En attente », avec un compteur dans le menu, mais aucune alerte ni relance selon l'ancienneté. | `BE/web/MiscControllers.java` (`/api/orientations`), `FE/components/Shell.tsx` |
| Guichet unique | ABSENT | Aucun point d'entrée unique multi-prestations. | — |

**b. Fonctionnalités utiles non demandées** : décision « a rejoint / n'a pas rejoint » qui affecte automatiquement le bénéficiaire au nouvel établissement et conserve l'établissement d'origine (« orienté par ») ; historique des affectations avec copie de la fiche ; pièces jointes sur l'orientation (PDF, JPEG, PNG).
(`BE/service/OrientationService.java`, `DB/V6__historique_affectations.sql`, `DB/V16__orientation.sql`)

**c. Ce qui manque et évolution proposée**

| Manque | Évolution | Effort |
|---|---|---|
| Aucun dossier de demande avant admission (CAS/EMF) | Créer une entité « demande / accueil » avec évaluation, besoins, statut, détachée du bénéficiaire hébergé | Grand |
| Orientation limitée à CAPE | Ouvrir l'orientation à toutes les catégories | Moyen |
| Pas de retour pour une orientation externe | Ajouter statut et date de réponse aussi pour l'externe | Petit |
| Pas de relance | Alerte sur les orientations « en attente » depuis plus de N jours | Petit |
| AMO non suivie | Champ « demande AMO déposée / obtenue » avec dates | Petit |

---

### MP2 — Mise à l'abri et urgence (SAMU social) : couverture **aucune**

Aucune table, API ni écran pour les tournées, interventions de terrain, hébergement d'urgence, places disponibles, admissions confirmées, nuitées ou suivi après sortie (recherche sur `samu`, `tournée`, `nuitée`, `places` sans résultat dans le code et les migrations). Un code de « situation de difficulté » nommé « Enfant en situation de rue » existe dans la fiche CAPE (`BE/service/FicheCape.java`, code `RUE`) : c'est une information descriptive, pas un processus.
**Évolution** : module à créer (tournées, interventions, places, nuitées) — effort **grand**.

---

### MP3 — Protection de l'enfance et familles (SIIPE, CAPE, UPE, crèches)

**a. Besoins et statuts**

| Besoin | Statut | Fonctionnalité existante | Fichier preuve |
|---|---|---|---|
| Signalement | ABSENT | Pas d'entité de signalement (réception, source, urgence). Le dossier démarre à l'accueil dans un centre. | `DB/V1…V19` (aucune table dédiée) |
| Évaluation | PARTIEL | La fiche CAPE décrit la situation (difficultés multiples, scolaire, familiale, professionnelle, santé psychique, comportement, violence, handicap, témoignage de la famille). Pas d'évaluation datée ni de plan d'intervention. | `BE/service/FicheCape.java`, `BE/service/FicheCodec.java`, `FE/components/FicheCapeSection.tsx` |
| Orientation | RÉALISÉ (interne) / PARTIEL (externe) | Voir MP1. | `BE/service/OrientationService.java` |
| Retour du partenaire | PARTIEL | Réponse « a rejoint / n'a pas rejoint » pour l'orientation interne ; rien pour un partenaire externe. | `BE/service/OrientationService.java` |
| Clôture | PARTIEL | Date et motif de sortie dans la fiche CAPE ; la date de sortie est renseignée automatiquement quand le bénéficiaire quitte un centre. Pas de procédure de clôture ni de statut « dossier clos ». | `BE/service/FicheCape.java` (`dateSortie`, `motifSortie`), `BE/service/HistoryService.java` |
| Réinsertion | PARTIEL | Fiche EPS : « sorti / retour en famille », soutien à l'insertion (nature de l'aide), besoins d'insertion économique. Aucun suivi après sortie. | `BE/service/Fiche.java` (`sortiRetour`, `soutienInsertion`) |
| Inscriptions en crèche | ABSENT | Aucune notion de crèche (recherche sans résultat). | — |
| Accès réservés aux agents habilités | RÉALISÉ | Rôles CAPE distincts ; filtrage côté serveur par province et par domaine ; téléchargement des pièces jointes et exports journalisés ; comptes régionaux en lecture seule. | `BE/service/Scope.java`, `BE/service/AuditService.java`, `BE/config/SecurityConfig.java` |
| Déploiement par province | RÉALISÉ | Un compte CAPE par province créé par fichier (hors dépôt), centres rattachés à une association technique « Entraide Nationale » par province, tableau de bord par province. | `BE/seed/AccountProvisioner.java`, `DB/V13__cape_upe.sql`, `BE/service/StatsService.java` |
| UPE | PARTIEL | La catégorie est nommée « CAPE / UPE » et des programmes « CAPE » ou « UPE » se distinguent dans le catalogue (règle d'association). Pas de traitement propre à l'UPE. | `DB/V13__cape_upe.sql`, `BE/service/EtablissementService.java` (`resolveAssociation`) |
| SIIPE | ABSENT | Aucune intégration ni identifiant SIIPE. | — |

**b. Fonctionnalités utiles non demandées** : alerte « fiches incomplètes » (anomalies) ; contrôle des doublons à la saisie (nom FR + prénom FR + date de naissance, tolérant aux variantes) ; rubriques médicale, judiciaire (peines) et scolaire avec pièces jointes ; carte de localisation des établissements avec contrôle de la commune.

**c. Ce qui manque et évolution proposée**

| Manque | Évolution | Effort |
|---|---|---|
| Signalement | Entité « signalement » (source, date, urgence, évaluation, décision) avec passage vers un dossier CAPE | Grand |
| Clôture formelle | Statut du dossier (ouvert, clos, transféré) et motif normalisé | Petit |
| Retour du partenaire externe | Statut et date de réponse pour l'orientation externe | Petit |
| Crèches | Module d'inscription (demande, liste d'attente, affectation) | Grand |
| Lien SIIPE | Définir l'identifiant commun et l'échange | À CONFIRMER (dépend du SIIPE) |

---

### MP4 — Aide spéciale aux enfants en établissement (EPS, ANSS)

**a. Besoins et statuts**

| Besoin | Statut | Fonctionnalité existante | Fichier preuve |
|---|---|---|---|
| Éligibilité | PARTIEL | La fiche détaillée porte la situation sociale (abandonné, orphelin, en situation difficile), RNP, RSU, liens familiaux. Aucune règle d'éligibilité calculée. | `BE/service/Fiche.java` |
| Registre | PARTIEL | Les enfants des catégories « enfants en situation difficile », « scolarisation » et « complexes » sont enregistrés avec leur fiche, listés, exportables. Pas de numéro de registre propre. | `BE/service/Fiche.java` (`CATEGORIES`), `BE/web/BeneficiaryController.java` |
| Jugement d'abandon | PARTIEL | Case oui/non, obligatoire si « abandonné ». Pas de numéro, de date ni de pièce du jugement. | `BE/service/FicheCodec.java` |
| Transmission à l'ANSS | ABSENT | — | — |
| Dépôt | ABSENT | — | — |
| Récépissé | ABSENT | — | — |
| Décision | ABSENT | — | — |
| Réclamation sous 30 jours | ABSENT | Aucun délai ni échéance. | — |
| État par établissement (déposées, acceptées, refusées, en attente) | ABSENT | Seul le nombre de bénéficiaires par établissement est calculé. | `BE/service/StatsService.java` |

**b. Utile non demandé** : liste des fiches incomplètes (dont « jugement d'abandon » manquant), qui aide à préparer les dossiers.

**c. Évolution proposée** : créer une entité « demande ANSS » liée au bénéficiaire (statut, dates de dépôt, récépissé et décision, pièces jointes, échéance de réclamation) et un tableau de bord par établissement — effort **grand**. Prérequis : confirmer avec l'ANSS le format d'échange (À CONFIRMER).

---

### MP5 — Handicap (COAPH)

**a. Besoins et statuts**

| Besoin | Statut | Fonctionnalité existante | Fichier preuve |
|---|---|---|---|
| Orientation | PARTIEL | Orientation générique CAPE (voir MP1). Aucune orientation spécifique handicap. | `BE/service/SuiviType.java` |
| Scolarisation | PARTIEL | Niveau scolaire et poursuite d'études dans la fiche EPS ; situation scolaire dans la fiche CAPE ; décisions scolaires dans le suivi CAPE. | `BE/service/Fiche.java`, `BE/service/FicheCape.java` |
| Aides techniques | ABSENT | — | — |
| Stocks | ABSENT | Aucune table de stock ni de matériel. | `DB/V1…V19` |
| Insertion professionnelle | PARTIEL | Situation « activité professionnelle » ou « formation », besoin d'insertion économique, soutien à l'insertion. Pas de suivi d'emploi. | `BE/service/Fiche.java` |
| Lien subvention ↔ prestation ↔ bénéficiaire | PARTIEL | Chaque élément existe séparément (subvention annuelle de l'établissement, prestations de l'établissement, prestation reçue par un bénéficiaire CAPE) mais rien ne les relie. | `DB/V7__programmes_subventions_audits.sql`, `BE/service/SuiviService.java` |
| Traçabilité demande → décision → sortie de stock → remise | ABSENT | — | — |

**À noter** : la catégorie « Personnes en situation de handicap » existe pour les établissements, mais ses bénéficiaires n'ont **que** la fiche d'identité de base (pas de fiche détaillée), sauf exception activée par établissement. Le type et le degré de handicap sont saisis dans la fiche EPS (enfants), la fiche CAPE (oui/non et type) et la rubrique médicale du suivi CAPE. (`BE/service/Fiche.java`, `BE/service/FicheCape.java`, `DB/V11__etablissement_fiche_detaillee.sql`)

**c. Évolution proposée** : fiche handicap (taux, certificat, type d'aide), registre de demandes d'aides techniques et suivi de stock (entrées, sorties, remise) — effort **grand**.

---

### MP6 — Formation et insertion (CEF, E-Formation) : couverture **aucune**

Aucune inscription, assiduité, certification ni enquête d'insertion à six mois (recherche sur `formation`, `assiduité`, `certification` : seuls des **champs descriptifs** de la fiche EPS apparaissent : situation « en formation », diplômes, besoin « formation professionnelle », « soutien à l'insertion », et une valeur « formation professionnelle » dans la situation scolaire de la fiche CAPE — `BE/service/Fiche.java`, `BE/service/FicheCape.java`). Aucun lien avec E-Formation.
**Évolution** : soit une interface avec E-Formation (À CONFIRMER), soit un module cohortes/sessions/présences/certificats/enquête — effort **grand**.

---

### MP7 — Établissements de protection sociale

**a. Besoins et statuts**

| Besoin | Statut | Fonctionnalité existante | Fichier preuve |
|---|---|---|---|
| Référentiel des sites | RÉALISÉ | Fiche établissement : nom FR/AR, code, adresse, téléphone, fax, commune, position GPS contrôlée sur le contour de la commune, local (type, utilisation, état de construction, loyer), responsable, programmes et prestations ; liste filtrable et paginée ; archivage. | `DB/V1__schema.sql`, `DB/V10__etablissement_donnees.sql`, `BE/service/EtablissementService.java`, `FE/app/(app)/etablissements/` |
| Catégorie | RÉALISÉ | 7 catégories issues des fichiers Excel + CAPE/UPE ; une seule par établissement. | `backend/src/main/resources/seed/categories.json`, `DB/V4`, `DB/V13` |
| Gestionnaire | RÉALISÉ | Chaque établissement dépend d'une association, elle-même d'une province. | `DB/V1__schema.sql` |
| Financeurs | PARTIEL | Subvention annuelle (montant) et « qui paie le loyer ». Pas de liste des financeurs ni de répartition. | `DB/V7`, `DB/V10` (`loyer_payeur`) |
| Capacité autorisée | ABSENT | Aucun champ de capacité (recherche sans résultat dans les migrations). | `DB/V1…V19` |
| Présences simultanées | ABSENT | Le nombre de bénéficiaires « actifs » est compté, mais il s'agit d'un effectif enregistré, pas d'une présence quotidienne. | `BE/service/StatsService.java` |
| Admissions et sorties | PARTIEL | Date d'adhésion/d'accueil et de sortie dans les fiches ; historique des affectations ; journal des créations. Pas de compteur d'entrées/sorties par période. | `BE/service/Fiche.java`, `BE/service/HistoryService.java`, `DB/V6` |
| Demandes en attente | ABSENT | Sauf les orientations CAPE en attente (voir MP1). | — |
| Fermetures | PARTIEL | Archivage/réactivation d'un établissement (état actif ou non) ; sans date ni motif de fermeture. | `BE/web/AssociationController.java` (`archive`/`unarchive`) |
| Besoins de mise à niveau | PARTIEL | État de construction (bon, moyen, mauvais) et **audits** avec recommandation et pièces jointes. Pas de chiffrage ni de priorisation. | `DB/V7` (`etablissement_audits`), `DB/V10` |
| Date de dernière mise à jour | PARTIEL | La date est enregistrée en base (`updated_at`) mais n'est pas affichée ni utilisable comme indicateur de fraîcheur. | `DB/V1__schema.sql`, `BE/web/Dtos.java` |
| Taux d'occupation | ABSENT | Impossible sans capacité autorisée. | — |
| Urbain / rural | PARTIEL | Champ « milieu » obligatoire à la saisie ; non repris dans le tableau de bord. | `DB/V10`, `FE/app/(app)/etablissements/page.tsx` |

**b. Fonctionnalités utiles non demandées** : personnel de chaque établissement avec import des agents depuis SUIVI RH ; carte avec contour des 1 521 communes ; contrôle de cohérence adresse/commune/coordonnées ; données de 1 061 établissements chargées au démarrage depuis l'Excel de référence.

**c. Évolution proposée**

| Manque | Évolution | Effort |
|---|---|---|
| Capacité autorisée et taux d'occupation | Champ « capacité autorisée » (à la saisie ou à l'import) puis indicateur effectif ÷ capacité | Petit |
| Présences simultanées | Décider si l'effectif enregistré suffit, sinon saisie périodique (mensuelle) des présences | Moyen |
| Admissions/sorties | Vue agrégée par établissement et par période (les dates existent déjà) | Petit |
| Fermeture | Date et motif de fermeture à l'archivage | Petit |
| Fraîcheur des données | Afficher « dernière mise à jour » et filtrer les établissements non mis à jour depuis N mois | Petit |
| Indicateurs urbain/rural | Ajouter la répartition au tableau de bord | Petit |

---

### MP8 — Partenariats, conventions et subventions (dont eWorld, ONCF)

**a. Besoins et statuts**

| Besoin | Statut | Fonctionnalité existante | Fichier preuve |
|---|---|---|---|
| Profils associatifs | PARTIEL | Association = **nom arabe + province** uniquement (unique par province), nombre d'établissements et de bénéficiaires. Pas de statut juridique, bureau, contacts ni documents. | `DB/V1__schema.sql`, `BE/web/AssociationController.java` |
| Conventions et engagements | ABSENT | Aucune table de convention. | `DB/V1…V19` |
| Montants prévus | PARTIEL | Un seul montant « subvention » par établissement et par année (pas de distinction prévu/versé). | `DB/V7` (`etablissement_subventions`) |
| Montants versés, dates de paiement | ABSENT | — | — |
| Prestations justifiées | ABSENT | Les « audits » sont des recommandations d'inspection, pas des justificatifs de dépenses. | `DB/V7` (`etablissement_audits`) |
| Identifiants communs | PARTIEL | Numéro de licence et code établissement ; code HCP des communes ; code province/région ; PPR (identifiant SUIVI RH) du personnel. Le CIN du bénéficiaire est **facultatif**. Pas d'identifiant d'association commun (RNA, ICE…). | `DB/V1`, `DB/V9`, `DB/V17__communes.sql` |
| eWorld, ONCF | ABSENT | Aucune référence dans le code. | — |

**Fait notable** : le dépôt contient un script SQL ponctuel d'import des subventions 2026 (rapprochement par numéro de licence). Il montre que l'alimentation se fait aujourd'hui hors application. (`scripts/subventions-2026.sql`)

**c. Évolution proposée** : étendre le profil d'association ; créer « convention » (objet, période, engagement) → « échéancier » (prévu, versé, date) → « justificatifs » ; définir un identifiant d'association commun avec les autres systèmes — effort **grand** ; liens eWorld/ONCF : À CONFIRMER.

---

## 4. Données et échanges

**Principales entités** (base MySQL, schéma Flyway `DB/V1…V19`)

| Entité | Table | Remarques |
|---|---|---|
| Région, province, commune | `regions`, `provinces`, `communes` | 12 régions, 82 provinces, 1 523 communes dont 1 521 avec contour |
| Catégorie | `categories` | Cible de l'établissement (8 catégories dont CAPE/UPE) |
| Association | `associations` | Rattachée à une province ; une association « système » par province pour les centres CAPE |
| Établissement | `etablissements` | Rattaché à une association, une catégorie et une commune |
| Bénéficiaire | `beneficiaires` | Rattaché à un établissement ; fiche détaillée en JSON ; suppression logique (statut `ARCHIVE`) |
| Affectations | `beneficiary_assignments` | Historique des établissements successifs |
| Suivi CAPE | `suivi_entries`, `suivi_files` | Entrées datées par rubrique et pièces jointes |
| Catalogue | `programmes`, `prestations`, tables de liaison avec l'établissement | |
| Subventions, audits | `etablissement_subventions`, `etablissement_audits`, `etablissement_audit_files` | |
| Personnel | `personnel` | Agents (importés de SUIVI RH) et externes |
| Comptes, journal | `users`, `audit_log`, `app_settings` | |

**Identifiants utilisés**

- **Bénéficiaire** : numéro interne automatique ; CIN **facultatif** mais unique (format `AB123456`) ; **clé de dédoublonnage** = nom et prénom FR normalisés, triés, + date de naissance. Un numéro de dossier existe dans la fiche CAPE (non unique en base).
- **Association** : numéro interne ; unicité = province + nom arabe.
- **Établissement** : numéro interne ; numéro de licence (facultatif) ; code établissement (facultatif) ; unicité = association + nom arabe.
- **Personnel** : PPR (identifiant SUIVI RH, unique) ; CIN unique.

**API** (préfixe `/api`) : authentification, référentiels, associations, établissements, bénéficiaires (liste, contrôle de doublon, création, modification, suppression, export CSV et PDF), suivi, orientations, programmes/prestations, subventions, audits, personnel, SUIVI RH, statistiques, anomalies, comptes, journal. (`BE/web/*.java`, résumé dans `README.md`)

**Imports** : référentiels chargés au premier démarrage depuis des fichiers JSON (régions, provinces, catégories, associations, établissements, communes) ; comptes provinciaux créés depuis un fichier CSV hors dépôt ; script SQL ponctuel de subventions. **Pas d'import de bénéficiaires** (explicitement hors périmètre : l'application démarre vide). (`BE/seed/*.java`, `README.md`)

**Exports** : liste des bénéficiaires en **CSV** (UTF-8, protégé contre l'injection de formules) et en **PDF** (bilingue, regroupé par association et établissement, zone de signature), limités au périmètre de l'utilisateur et journalisés. Aucun export des établissements, associations, subventions ou statistiques. (`BE/web/BeneficiaryController.java`, `BE/pdf/BeneficiaryPdf.java`)

**Liens avec d'autres systèmes** : **SUIVI RH** (lecture seule, appelée uniquement par le serveur, avec authentification par jeton ou signature, cache et limite de débit) pour le personnel et le responsable d'établissement. Aucun lien avec SIIPE, ANSS, eWorld, ONCF, COAPH, AMO/CNSS, E-Formation. Les cartes utilisent des fonds de carte externes (OpenFreeMap, Esri) au moment de l'affichage. (`BE/suivirh/*.java`, `FE/components/MapPicker.tsx`)

---

## 5. Indicateurs et tableaux de bord déjà calculables

| Indicateur | Définition | Où |
|---|---|---|
| Total des bénéficiaires actifs | Nombre de bénéficiaires non archivés dans le périmètre de l'utilisateur | Tableau de bord |
| Filles / garçons, % de filles | Répartition par sexe | Tableau de bord |
| Tranches d'âge | 0–5, 6–12, 13–17, 18–59, 60+ ans, calculées à la date du jour | Tableau de bord |
| Bénéficiaires par catégorie | Selon la catégorie de l'établissement | Tableau de bord |
| Établissements par catégorie, associations, établissements actifs, provinces | Comptages (hors association système) | Tableau de bord |
| Bénéficiaires par province | Nombre par province, les 12 premières, et les 30 provinces les moins servies | Tableau de bord |
| Bénéficiaires par établissement | 15 plus grands effectifs | Tableau de bord |
| Dernières fiches saisies | 6 plus récentes | Tableau de bord |
| Fiches incomplètes (anomalies) | Bénéficiaires dont un champ obligatoire de la fiche manque, détail par champ | Tableau de bord et page Anomalies |
| Orientations CAPE en attente | Nombre d'orientations internes sans réponse | Menu (compteur) |
| Journal d'activité | Connexions, saisies, modifications, exports, par utilisateur et période | Page Journal (administrateur) |

*Calculables avec le code actuel sans développement lourd, mais non présentés* : effectif par établissement rapporté à la capacité (si capacité ajoutée), ancienneté moyenne des séjours (dates d'accueil/sortie), orientations acceptées vs refusées, subventions par année et par province, répartition urbain/rural.

Source : `BE/service/StatsService.java`, `BE/service/AnomalyService.java`, `FE/app/(app)/dashboard/page.tsx`.

---

## 6. Sécurité

| Sujet | Constat | Preuve |
|---|---|---|
| Authentification | Compte e-mail + mot de passe ; jeton JWT dans un cookie `HttpOnly` et `SameSite=Strict` (`Secure` activable) ; mots de passe hachés BCrypt (coût 11). | `BE/config/SecurityConfig.java`, `BE/web/AuthController.java` |
| Politique de mot de passe | 12 caractères minimum avec majuscule, minuscule, chiffre et caractère spécial ; refus des mots courants, suites et répétitions, et des éléments du nom du compte ; changement obligatoire à la première connexion et tous les 6 mois ; mot de passe par défaut fourni par configuration (jamais dans le code). | `BE/service/PasswordPolicy.java`, `DB/V14__password_changed_at.sql` |
| Verrouillage | 15 minutes après 5 échecs ; message identique pour tous les échecs. | `BE/service/AuthService.java`, `README.md` |
| Rôles et périmètre | Filtrage **côté serveur** par province/région et par domaine (EPS/CAPE) ; compte régional en lecture seule ; gel possible de la saisie provinciale ; comptes et journal réservés à l'administrateur national. | `BE/service/Scope.java`, `BE/web/MiscControllers.java` |
| Journalisation | Journal d'audit avec date, utilisateur, action, entité : connexions (réussies, échouées, refusées), saisies, modifications, suppressions, exports CSV/PDF, téléchargements de pièces, gestion des comptes. **Les consultations de fiches ne sont pas journalisées.** | `BE/service/AuditService.java`, `DB/V1__schema.sql` |
| Protection des données sensibles | Suppression logique (rien n'est effacé) ; pièces jointes vérifiées sur le contenu, stockées sous un nom aléatoire, 10 Mo maximum ; export CSV protégé contre l'injection de formules ; secrets uniquement dans l'environnement (`.env`, hors dépôt) ; fiches santé/handicap/judiciaire accessibles aux seuls comptes de leur périmètre. **Pas de chiffrement des champs sensibles en base** (à confirmer côté hébergement). | `BE/service/FileStorage.java`, `.env.example`, `.gitignore` |
| Autres | Pas d'authentification à deux facteurs ; pas de réinitialisation du mot de passe par l'utilisateur (l'administrateur le réinitialise) ; sauvegardes nocturnes compressées conservées 14 jours. | `README.md`, `scripts/backup.sh` |
| Conformité | Aucun élément du code ne traite le consentement ou la conformité à la loi 09-08 (CNDP). | À CONFIRMER |

**Observation lors de l'exécution locale** : l'envoi d'une fiche détaillée EPS **incomplète** (champs facultatifs omis) via l'API a provoqué une erreur interne (réponse 500, valeur nulle dans le contrôle des besoins) au lieu d'un message de validation. L'interface complète toujours ces champs, donc l'utilisateur ne le rencontre pas, mais c'est un point de robustesse à corriger (`BE/service/FicheCodec.java`, contrôle des besoins).

---

## 7. Captures d'écran

Prises en **environnement local jetable** (base MySQL créée pour l'occasion, application démarrée sur le poste de travail, jamais la production), avec des **données fictives** : 1 association, 4 établissements et 7 bénéficiaires inventés (« Alpha Test », « Bravo Demo », etc.). Les 1 011 associations et 1 061 établissements du référentiel chargé au démarrage ont été supprimés de cette base locale avant les captures, pour n'afficher aucun nom réel. Aucun mot de passe ni clé n'apparaît. Le fond de carte n'est pas visible : le réseau du poste ne permet pas de charger les tuiles de carte (le repère de position est visible, le fond est blanc).

Dossier : `captures_benef_collecte/`

| Fichier | Macro-processus | Ce que l'écran montre | Besoin auquel il répond |
|---|---|---|---|
| `GEN_connexion.png` | Commun | Écran de connexion | Accès réservé aux agents habilités |
| `GEN_tableau-de-bord.png` | Commun | Totaux, sexe, âge, catégories, provinces, établissements, dernières fiches | Indicateurs (section 5) ; MP7 |
| `GEN_anomalies-fiches.png` | Commun | Liste des fiches incomplètes | Qualité des données ; MP4 (registre) |
| `GEN_personnel-etablissements.png` | Commun / MP7 | Personnel affecté aux établissements | Référentiel des sites |
| `GEN_journal-audit.png` | Commun | Journal d'audit (actions, utilisateurs) | Traçabilité, sécurité |
| `GEN_utilisateurs.png` | Commun | Comptes, rôles, périmètres, état | Accès par province, gestion des comptes |
| `MP1_orientations-recues.png` | MP1 / MP3 | Orientation reçue, fiche transmise, décision « a rejoint / n'a pas rejoint » | Orientation, transmission, date de réponse |
| `MP3_liste-beneficiaires.png` | MP3 | Liste paginée avec filtres, exports CSV/PDF | Registre, exports |
| `MP3_formulaire-nouveau-beneficiaire.png` | MP3 | Saisie d'un bénéficiaire avec contrôle de doublons | Saisie contrôlée |
| `MP3_formulaire-fiche-cape.png` | MP3 | Fiche CAPE d'un enfant (situation, santé, famille) | Évaluation |
| `MP3_suivi-beneficiaire-cape.png` | MP3 | Suivi : prestations, orientation, médical, judiciaire, contact | Suivi des statuts, prestation reçue |
| `MP4_formulaire-fiche-eps.png` | MP4 | Fiche détaillée EPS (situation sociale, jugement d'abandon, besoins) | Registre, jugement d'abandon |
| `MP5_formulaire-beneficiaire-handicap.png` | MP5 | Bénéficiaire d'un établissement « handicap » (identité uniquement) et historique des affectations | Constat : pas de fiche handicap dédiée |
| `MP7_liste-etablissements.png` | MP7 | Liste filtrable des établissements | Référentiel des sites |
| `MP7_fiche-etablissement.png` | MP7 / MP8 | Informations générales, local, localisation, programmes, subvention, audit | Référentiel, subvention, mise à niveau |
| `MP8_liste-associations.png` | MP8 | Liste des associations par province | Profils associatifs |
| `MP8_catalogue-programmes-prestations.png` | MP8 / MP1 | Catalogue des programmes et prestations | Prestations proposées |

**Écrans non capturés** : changement obligatoire du mot de passe (le premier compte a déjà été utilisé pour la préparation) ; version arabe des écrans ; écrans sans objet pour MP2 et MP6 (aucune fonctionnalité).

---

## 8. Questions auxquelles le code ne répond pas

1. **Déploiement** : l'application est-elle en exploitation ? Depuis quand, sur quel hébergement, avec quelle exposition (réseau interne ou Internet) ? Quelle politique de sauvegarde hors du serveur ?
2. **Territoires couverts** : toutes les provinces saisissent-elles réellement ? Seuls les comptes CAPE et EPS créés par fichier existent-ils, et pour quelles provinces ?
3. **Nombre d'utilisateurs** : le code crée au premier démarrage 1 administrateur national, 2 administrateurs de domaine, 12 comptes régionaux et 82 comptes provinciaux (observé à l'exécution locale ; le `README.md` indique que les comptes provinciaux sont désormais créés par fichier), mais le nombre réel d'utilisateurs actifs est inconnu.
4. **Volumes** : l'objectif annoncé est d'environ 112 000 bénéficiaires (ancien Excel). Le nombre réellement saisi est inconnu (l'application démarre vide, sans import).
5. **Responsable métier** et propriétaire des données (direction, division) : non indiqués.
6. **Périmètre fonctionnel voulu** : l'application doit-elle rester un registre de bénéficiaires hébergés, ou devenir le SI des 8 macro-processus ? Les besoins MP2, MP4 (ANSS), MP5 (stocks), MP6 et MP8 (conventions, paiements) exigent des modules nouveaux.
7. **Systèmes tiers** : SIIPE, ANSS, COAPH, eWorld, ONCF, E-Formation, AMO : existent-ils sous forme d'API ou de fichiers, et quel identifiant commun (CIN, numéro de dossier, identifiant d'association) faut-il retenir ? Le CIN étant facultatif ici, le rapprochement des personnes est fragile.
8. **Conformité** : conformité CNDP (loi 09-08), durée de conservation des données et du journal, chiffrement des données de santé ou judiciaires : non traités dans le code.
9. **Statut des mots de passe par défaut et rotation des secrets** en exploitation : non vérifiable depuis le dépôt.
10. **Qualité du référentiel** : les noms arabes des provinces et leurs rattachements régionaux sont indiqués comme « à relire » dans la documentation (`docs/PRD.md` §7).
