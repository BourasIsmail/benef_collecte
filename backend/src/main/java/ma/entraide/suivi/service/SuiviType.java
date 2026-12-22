package ma.entraide.suivi.service;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** The follow-up sub-folders of a CAPE beneficiary: allowed keys, date keys and whether attachments are accepted. */
public enum SuiviType {
    MEDICAL(List.of("situationMedicale", "typeHandicap", "historiqueMedicale", "medecin", "utilisationMedicament", "date", "observation"), Set.of("date"), "date", true),
    SOCIAL(List.of("situationDifficulte", "typeViolence", "degre", "sourceViolence", "lieuViolence", "dateViolence", "violenceRepetee", "observation"), Set.of("dateViolence"), "dateViolence", false),
    JUDICIAIRE(List.of("peine", "peinesCriminelles", "duree", "lieux", "date", "description"), Set.of("date"), "date", true),
    SCOLAIRE(List.of("type", "date", "decisions"), Set.of("date"), "date", true),
    ACCOMPAGNEMENT(List.of("preciserAccompagnement", "nomAccompagnement", "prenomAccompagnement", "adresseAccompagnement", "telephoneAccompagnement", "emailAccompagnement"), Set.of(), null, false),
    /** Orientation of the beneficiary towards an établissement of the province (INTERNE, needs the answer of the receiving account) or an external structure. */
    ORIENTATION(List.of("orientation", "structureExterne", "etablissementId", "etablissementNom", "etablissementNomFr", "dateOrientation", "motif",
            "origineId", "statutOrientation", "dateDecision", "decisionPar"), Set.of("dateOrientation", "dateDecision"), "dateOrientation", true),
    /** Legacy "besoins exprimés": no longer offered by the interface, existing entries are kept. */
    BESOIN(List.of("libelle", "description"), Set.of(), null, false),
    /** Prestations received: programme and prestation come from the catalogue (names are filled in by the server). */
    PRESTATION(List.of("etablissementId", "etablissementNom", "etablissementNomFr", "programmeId", "prestationId", "programmeNomFr", "programmeNomAr", "prestationNomFr", "prestationNomAr", "orientation", "serviceInterne", "dateDebut", "statut", "description"), Set.of("dateDebut"), "dateDebut", true);

    public final List<String> keys;
    public final Set<String> dateKeys;
    public final String mainDateKey;
    public final boolean files;

    /** Closed lists (select fields): key -> allowed codes. Other keys are free text. */
    public Map<String, Set<String>> options() {
        return switch (this) {
            case MEDICAL -> Map.of("situationMedicale", Set.of("PHYSIQUE", "PSYCHIQUE", "CHRONIQUE", "HANDICAP"), "utilisationMedicament", Set.of("OUI", "NON"),
                    "typeHandicap", Set.of("MOTEUR", "AUDITIF", "VISUEL", "INTELLECTUEL", "MULTIPLE", "AUTRE"));
            case ORIENTATION -> Map.of("orientation", Set.of("INTERNE", "EXTERNE"));
            case SOCIAL -> Map.of("situationDifficulte", Set.of("VIOLENCE", "ABANDON", "NEGLIGENCE", "EXPLOITATION"));
            case JUDICIAIRE -> Map.of("peine", Set.of("CRIMINELLES", "CORRECTIONNELLES", "DE_POLICE"),
                    "peinesCriminelles", Set.of("PEINE_DE_MORT", "RECLUSION", "DETENTION_CRIMINELLE"));
            case PRESTATION -> Map.of("orientation", Set.of("INTERNE", "EXTERNE"));
            case SCOLAIRE -> Map.of("type", Set.of("MEDICALE", "SCOLAIRE", "JUDICIAIRE", "SOCIAL"));
            default -> Map.of();
        };
    }

    SuiviType(List<String> keys, Set<String> dateKeys, String mainDateKey, boolean files) {
        this.keys = keys; this.dateKeys = dateKeys; this.mainDateKey = mainDateKey; this.files = files;
    }
}
