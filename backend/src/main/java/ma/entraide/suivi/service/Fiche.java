package ma.entraide.suivi.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Detailed record kept (as JSON) for beneficiaries of the child-care / schooling / complex categories. */
public record Fiche(
        String lieuNaissance, LocalDate dateAdhesion,
        Boolean rnp, Boolean rsu,
        String situationSociale, Boolean jugementAbandon, Boolean liensFamiliaux,
        Boolean handicap, String handicapType, String handicapDegre, String handicapDetails,
        String niveauScolaire, Boolean poursuitEtudes, List<String> diplomes,
        String situationBeneficiaire, List<String> besoins,
        Boolean serviceMilitaire, Boolean antecedentsJudiciaires, Boolean soutienInsertion, String propositionsEquipe,
        Boolean sortiRetour, LocalDate dateSortie, String demandeAvantSortie,
        String typeOrphelin, List<String> natureSoutien) {

    /** Category codes (categories.json) whose beneficiaries carry a fiche. */
    public static final Set<String> CATEGORIES = Set.of("enfants-difficiles", "scolarisation", "complexes");

    public static final Set<String> SITUATION_SOCIALE = Set.of("ABANDONNE", "DIFFICILE", "ORPHELIN");
    public static final Set<String> TYPES_ORPHELIN = Set.of("PERE", "MERE", "PARENTS");
    public static final Set<String> NATURES_SOUTIEN = Set.of("MATERIEL", "NATURE");
    public static final Set<String> NIVEAUX = Set.of("NON_SCOLARISE", "PRIMAIRE", "COLLEGE", "LYCEE", "FORMATION_PRO", "LICENCE", "MASTER", "DOCTORAT");
    public static final Set<String> HANDICAP_TYPES = Set.of("MOTEUR", "SENSORIEL", "MENTAL", "COMPOSE");
    /** « Détails » of the handicap is a closed list for these types; free text for the other ones. */
    public static final Map<String, Set<String>> HANDICAP_DETAILS = Map.of(
            "SENSORIEL", Set.of("AUDITIF", "VISUEL"),
            "MENTAL", Set.of("RETARD_MENTAL", "AUTISME", "TRISOMIE_21"));
    public static final Set<String> HANDICAP_DEGRES = Set.of("LEGER", "MOYEN", "PROFOND");
    public static final Set<String> SITUATIONS = Set.of("INACTIF", "SCOLARISE", "ACTIVITE_PRO", "FORMATION");
    public static final Set<String> DIPLOMES = Set.of("AUCUN", "PRIMAIRE", "COLLEGE", "FORMATION_PRO", "BAC", "LICENCE", "MASTER",
            "DUT", "DEUG", "INGENIEUR", "SERVICE_MILITAIRE", "DOCTORAT");
    /** Needs offered for each « situation du bénéficiaire » (the list changes with the situation). */
    public static final Map<String, Set<String>> BESOINS_PAR_SITUATION = Map.of(
            "INACTIF", Set.of("BOURSE_LOGEMENT", "AIDE_MATERIELLE", "SOUTIEN_PSY", "ETAT_CIVIL", "RSU", "CIN", "AMO", "ACTIVITE_GENERATRICE",
                    "INSERTION_ECONOMIQUE", "FORMATION_PRO", "PRISE_EN_CHARGE_TOTALE"),
            "SCOLARISE", Set.of("BOURSE_LOGEMENT", "BOURSE_ETUDES", "AIDE_MATERIELLE", "SOUTIEN_EDUCATIF", "ETAT_CIVIL", "CITE_UNIVERSITAIRE",
                    "RSU", "SOUTIEN_PSY", "AMO", "CIN"),
            "ACTIVITE_PRO", Set.of("BOURSE_LOGEMENT", "SOUTIEN_PSY", "AIDE_MATERIELLE", "RSU", "FORMATION_COMPLEMENTAIRE", "CIN", "INSERTION_ECONOMIQUE"),
            "FORMATION", Set.of("BOURSE_LOGEMENT", "SOUTIEN_PSY", "AIDE_MATERIELLE", "RSU", "AMO", "CIN"));
}
