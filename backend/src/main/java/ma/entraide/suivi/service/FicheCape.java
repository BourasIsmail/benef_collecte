package ma.entraide.suivi.service;

import java.time.LocalDate;
import java.util.Set;

/** Fiche of the CAPE category (centres d'accompagnement et de protection de l'enfance), stored as JSON in beneficiaires.fiche. */
public record FicheCape(
        String alias, String numeroDossier, String typePiece, String numeroPiece, String nationalite, String lieuNaissance, String adresse,
        Boolean visitesADomicile, LocalDate dateAccueil, LocalDate dateSortie, String motifSortie,
        String situationDifficulte, String situationScolaire, String situationFamiliale, String situationFamilialeAutre, String temoignageFamille,
        String descriptionPhysique, String etatSantePsychique, String etatComportement,
        String situationProfessionnelle, String sourceRevenu, String couvertureSociale, String revenuMensuel, String description,
        String nomPere, String nomMere, String nomTuteur, String telephoneParent, String adresseParent,
        String situationDifficulteAutre, String typeViolence, String degreViolence, String sourceViolence, String lieuViolence, LocalDate dateViolence,
        String violenceRepetee, String observationViolence, Boolean handicap, String typeHandicap) {

    public static final String CODE = "cape";

    public static final Set<String> TYPES_PIECE = Set.of("SANS", "CIN", "PASSEPORT", "ACTE_NAISSANCE");
    public static final Set<String> DIFFICULTES = Set.of("RUE", "HANDICAP", "CONFLIT_LOI", "VIOLENCE", "ABANDON", "TRAVAIL", "FEMME_VIOLENCE", "AGEE",
            "NON_ENREGISTRE", "MENDICITE", "MIGRATION", "ADDICTION", "AUTRE");
    public static final Set<String> SCOLAIRES = Set.of("SCOLARISE", "DESCOLARISE", "ANALPHABETE", "ALPHABETISATION", "ECOLE_CORANIQUE", "FORMATION_PRO",
            "NON_SCOLARISE", "EDUCATION_NON_FORMELLE", "EN_FORMATION_PRO", "DECROCHAGE");
    public static final Set<String> FAMILIALES = Set.of("CELIBATAIRE", "MARIE", "DIVORCE", "VEUF", "AUTRE");
    public static final Set<String> PSYCHIQUES = Set.of("SANS_TROUBLES", "AVEC_TROUBLES");
    public static final Set<String> COMPORTEMENTS = Set.of("AGITATION", "IMPULSIVITE", "AGRESSIVITE", "DESOBEISSANCE", "INSTABILITE");
    public static final Set<String> PROFESSIONNELLES = Set.of("ELEVE", "ETUDIANT", "FEMME_FOYER", "JOURNALIER", "SANS", "SALARIE_PRIVE", "SALARIE_PUBLIC", "RETRAITE");
    public static final Set<String> COUVERTURES = Set.of("AMO_TADAMON", "SANS", "AMO_CNSS", "AMO_CNOPS", "ASSURANCE_PRIVEE", "MUTUELLE");
    public static final Set<String> TYPES_HANDICAP = Set.of("MOTEUR", "AUDITIF", "VISUEL", "INTELLECTUEL", "MULTIPLE", "AUTRE");
    public static final Set<String> NATIONALITES = Set.of("MAROCAINE", "ETRANGERE");
    public static final Set<String> OUI_NON = Set.of("OUI", "NON");
    public static final Set<String> REVENUS = Set.of("MOINS_500", "500_1000", "1000_1500", "1500_2000", "PLUS_2000");

    /** Free-text nationalities written before the closed list: "marocaine" -> MAROCAINE, anything else non empty -> ETRANGERE. */
    public static String nationalite(String v) {
        if (v == null || v.isBlank()) return null;
        if (NATIONALITES.contains(v)) return v;
        String n = java.text.Normalizer.normalize(v.trim(), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(java.util.Locale.ROOT);
        if (n.startsWith("maroc") || v.contains("مغرب")) return "MAROCAINE";
        return "ETRANGERE";
    }
}
