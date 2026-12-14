package ma.entraide.suivi.service;

import java.time.LocalDate;
import java.util.List;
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
        Boolean sortiRetour, LocalDate dateSortie, String demandeAvantSortie) {

    /** Category codes (categories.json) whose beneficiaries carry a fiche. */
    public static final Set<String> CATEGORIES = Set.of("enfants-difficiles", "scolarisation", "complexes");

    public static final Set<String> SITUATION_SOCIALE = Set.of("ABANDONNE", "DIFFICILE", "ORPHELIN");
    public static final Set<String> NIVEAUX = Set.of("NON_SCOLARISE", "PRESCOLAIRE", "PRIMAIRE", "COLLEGE", "LYCEE", "FORMATION_PRO", "SUPERIEUR");
    public static final Set<String> HANDICAP_TYPES = Set.of("MENTAL", "MOTEUR", "AUDITIF", "VISUEL", "PSYCHIQUE", "MULTIPLE");
    public static final Set<String> HANDICAP_DEGRES = Set.of("LEGER", "MOYEN", "SEVERE", "PROFOND");
    public static final Set<String> SITUATIONS = Set.of("INACTIF", "SCOLARISE", "ACTIVITE_PRO", "FORMATION");
    public static final Set<String> DIPLOMES = Set.of("AUCUN", "PRIMAIRE", "COLLEGE", "FORMATION_PRO", "BAC", "LICENCE", "MASTER",
            "DUT", "DEUG", "INGENIEUR", "SERVICE_MILITAIRE", "DOCTORAT");
    public static final Set<String> BESOINS = Set.of("BOURSE_LOGEMENT", "AIDE_MATERIELLE", "SOUTIEN_PSY", "ETAT_CIVIL", "RSU", "CIN",
            "AMO", "ACTIVITE_GENERATRICE", "INSERTION_ECONOMIQUE", "FORMATION_PRO", "PRISE_EN_CHARGE_TOTALE");
}
