package ma.entraide.suivi.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.entraide.suivi.domain.Etablissement;
import ma.entraide.suivi.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.*;

/** Validates a Fiche and converts it to / from the JSON column. */
@Component
public class FicheCodec {
    private final ObjectMapper mapper;

    public FicheCodec(ObjectMapper mapper) { this.mapper = mapper; }

    public static boolean applies(Etablissement e) {
        if (e.getCategory() == null || appliesCape(e)) return false;
        return Fiche.CATEGORIES.contains(e.getCategory().getCode()) || e.isFicheDetaillee();
    }

    public static boolean appliesCape(Etablissement e) {
        return e.getCategory() != null && FicheCape.CODE.equals(e.getCategory().getCode());
    }

    /** Any category that carries a fiche (the common one or the CAPE one). */
    public static boolean hasFiche(Etablissement e) { return applies(e) || appliesCape(e); }

    /** CAPE fiche: validated, then stored as JSON. `cin` is the normalised CIN of the main form (a CIN piece type needs it). */
    public String prepareCape(Etablissement e, FicheCape f, String cin) {
        if (!appliesCape(e)) return null;
        if (f == null) throw new ApiException(HttpStatus.BAD_REQUEST, "FICHE_INVALID", Map.of("fiche", "required"));
        Map<String, String> bad = new LinkedHashMap<>();
        LocalDate today = LocalDate.now();
        if (blank(f.numeroDossier()) == null) bad.put("numeroDossier", "required");
        String nat = FicheCape.nationalite(f.nationalite());
        if (nat == null) bad.put("nationalite", "required");
        if (f.visitesADomicile() == null) bad.put("visitesADomicile", "required");
        if (f.dateAccueil() == null || f.dateAccueil().isAfter(today) || f.dateAccueil().getYear() < 1900) bad.put("dateAccueil", "invalid");
        List<String> difficultes = difficultes(f.situationDifficulte());
        if (difficultes == null) bad.put("situationDifficulte", "invalid");
        boolean difficulteAutre = difficultes != null && difficultes.contains("AUTRE"), violence = difficultes != null && difficultes.contains("VIOLENCE");
        if (difficulteAutre && blank(f.situationDifficulteAutre()) == null) bad.put("situationDifficulteAutre", "required");
        if (violence && blank(f.typeViolence()) == null) bad.put("typeViolence", "required");
        if (violence && blank(f.violenceRepetee()) != null && !in(f.violenceRepetee(), FicheCape.OUI_NON)) bad.put("violenceRepetee", "invalid");
        if (violence && f.dateViolence() != null && (f.dateViolence().isAfter(today) || f.dateViolence().getYear() < 1900)) bad.put("dateViolence", "invalid");
        if (f.handicap() == null) bad.put("handicap", "required");
        else if (f.handicap() && !in(f.typeHandicap(), FicheCape.TYPES_HANDICAP)) bad.put("typeHandicap", "required");
        if (!in(f.situationScolaire(), FicheCape.SCOLAIRES)) bad.put("situationScolaire", "invalid");
        if (!in(f.situationFamiliale(), FicheCape.FAMILIALES)) bad.put("situationFamiliale", "invalid");
        boolean autre = "AUTRE".equals(f.situationFamiliale());
        if (autre && blank(f.situationFamilialeAutre()) == null) bad.put("situationFamilialeAutre", "required");
        if (blank(f.descriptionPhysique()) == null) bad.put("descriptionPhysique", "required");
        if (!in(f.situationProfessionnelle(), FicheCape.PROFESSIONNELLES)) bad.put("situationProfessionnelle", "invalid");
        if (blank(f.etatSantePsychique()) != null && !in(f.etatSantePsychique(), FicheCape.PSYCHIQUES)) bad.put("etatSantePsychique", "invalid");
        if (blank(f.etatComportement()) != null && !in(f.etatComportement(), FicheCape.COMPORTEMENTS)) bad.put("etatComportement", "invalid");
        if ("RAMED".equals(f.couvertureSociale())) f = withCouverture(f, "AMO_TADAMON"); // former name of the scheme
        if (blank(f.couvertureSociale()) != null && !in(f.couvertureSociale(), FicheCape.COUVERTURES)) bad.put("couvertureSociale", "invalid");
        if (blank(f.revenuMensuel()) != null && !in(f.revenuMensuel(), FicheCape.REVENUS)) bad.put("revenuMensuel", "invalid");
        String type = blank(f.typePiece());
        if (type == null) bad.put("typePiece", "required");
        else if (!in(type, FicheCape.TYPES_PIECE)) bad.put("typePiece", "invalid");
        boolean withNumber = type != null && !"SANS".equals(type);
        if ("CIN".equals(type) && cin == null) bad.put("cin", "required");
        if (withNumber && !"CIN".equals(type) && blank(f.numeroPiece()) == null) bad.put("numeroPiece", "required");
        if (f.dateSortie() != null && (f.dateSortie().isAfter(today) || f.dateSortie().getYear() < 1900)) bad.put("dateSortie", "invalid");
        if (f.dateSortie() != null && f.dateAccueil() != null && f.dateSortie().isBefore(f.dateAccueil())) bad.put("dateSortie", "before_accueil");
        if (!bad.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "FICHE_INVALID", bad);
        boolean numeroPropre = withNumber && !"CIN".equals(type); // a CIN lives in the main (unique) cin column
        FicheCape clean = new FicheCape(txt(f.alias(), 120), txt(f.numeroDossier(), 60), type, numeroPropre ? txt(f.numeroPiece(), 40) : null,
                nat, txt(f.lieuNaissance(), 120), txt(f.adresse(), 300),
                f.visitesADomicile(), f.dateAccueil(), f.dateSortie(), txt(f.motifSortie(), 500),
                difficultes == null ? null : String.join(",", difficultes), f.situationScolaire(), f.situationFamiliale(), autre ? txt(f.situationFamilialeAutre(), 200) : null, txt(f.temoignageFamille(), 2000),
                txt(f.descriptionPhysique(), 4000), blank(f.etatSantePsychique()), blank(f.etatComportement()),
                f.situationProfessionnelle(), txt(f.sourceRevenu(), 200), blank(f.couvertureSociale()), blank(f.revenuMensuel()), txt(f.description(), 4000),
                txt(f.nomPere(), 120), txt(f.nomMere(), 120), txt(f.nomTuteur(), 120), txt(f.telephoneParent(), 30), txt(f.adresseParent(), 300),
                difficulteAutre ? txt(f.situationDifficulteAutre(), 200) : null,
                violence ? txt(f.typeViolence(), 200) : null, violence ? txt(f.degreViolence(), 120) : null, violence ? txt(f.sourceViolence(), 200) : null,
                violence ? txt(f.lieuViolence(), 200) : null, violence ? f.dateViolence() : null, violence ? blank(f.violenceRepetee()) : null,
                violence ? txt(f.observationViolence(), 4000) : null,
                f.handicap(), Boolean.TRUE.equals(f.handicap()) ? f.typeHandicap() : null);
        try { return mapper.writeValueAsString(clean); } catch (JsonProcessingException ex) { throw new IllegalStateException(ex); }
    }

    private static FicheCape withCouverture(FicheCape f, String c) {
        return new FicheCape(f.alias(), f.numeroDossier(), f.typePiece(), f.numeroPiece(), f.nationalite(), f.lieuNaissance(), f.adresse(), f.visitesADomicile(), f.dateAccueil(), f.dateSortie(), f.motifSortie(),
                f.situationDifficulte(), f.situationScolaire(), f.situationFamiliale(), f.situationFamilialeAutre(), f.temoignageFamille(), f.descriptionPhysique(), f.etatSantePsychique(), f.etatComportement(),
                f.situationProfessionnelle(), f.sourceRevenu(), c, f.revenuMensuel(), f.description(), f.nomPere(), f.nomMere(), f.nomTuteur(), f.telephoneParent(), f.adresseParent(),
                f.situationDifficulteAutre(), f.typeViolence(), f.degreViolence(), f.sourceViolence(), f.lieuViolence(), f.dateViolence(), f.violenceRepetee(), f.observationViolence(), f.handicap(), f.typeHandicap());
    }

    public FicheCape readCape(String json) {
        if (json == null || json.isBlank()) return null;
        try { return mapper.readValue(json, FicheCape.class); } catch (JsonProcessingException ex) { return null; }
    }

    /** JSON to store: null when the category carries no fiche; BAD_REQUEST FICHE_INVALID (with the field names) when incomplete. */
    public String prepare(Etablissement e, Fiche f) {
        if (!applies(e)) return null;
        if (f == null) throw new ApiException(HttpStatus.BAD_REQUEST, "FICHE_INVALID", Map.of("fiche", "required"));
        Map<String, String> bad = new LinkedHashMap<>();
        LocalDate today = LocalDate.now();
        if (f.dateAdhesion() == null || f.dateAdhesion().isAfter(today) || f.dateAdhesion().getYear() < 1900) bad.put("dateAdhesion", "invalid");
        if (!in(f.situationSociale(), Fiche.SITUATION_SOCIALE)) bad.put("situationSociale", "invalid");
        boolean abandonne = "ABANDONNE".equals(f.situationSociale());
        boolean orphelin = "ORPHELIN".equals(f.situationSociale());
        if (abandonne && f.jugementAbandon() == null) bad.put("jugementAbandon", "required");
        if (orphelin && !in(f.typeOrphelin(), Fiche.TYPES_ORPHELIN)) bad.put("typeOrphelin", "invalid");
        boolean soutien = Boolean.TRUE.equals(f.soutienInsertion());
        if (soutien && (f.natureSoutien() == null || f.natureSoutien().isEmpty() || !subset(f.natureSoutien(), Fiche.NATURES_SOUTIEN))) bad.put("natureSoutien", "invalid");
        if (!in(f.situationBeneficiaire(), Fiche.SITUATIONS)) bad.put("situationBeneficiaire", "invalid");
        boolean handicap = Boolean.TRUE.equals(f.handicap());
        if (handicap && !in(f.handicapType(), Fiche.HANDICAP_TYPES)) bad.put("handicapType", "invalid");
        if (handicap && !in(f.handicapDegre(), Fiche.HANDICAP_DEGRES)) bad.put("handicapDegre", "invalid");
        // closed list for sensorial/mental handicaps; an older free-text value that is not in the list is dropped
        var listed = handicap ? Fiche.HANDICAP_DETAILS.get(f.handicapType()) : null;
        String details = txt(f.handicapDetails(), 200);
        if (listed != null && details != null && !listed.contains(details)) details = null;
        if (f.niveauScolaire() != null && !f.niveauScolaire().isBlank() && !in(f.niveauScolaire(), Fiche.NIVEAUX)) bad.put("niveauScolaire", "invalid");
        if (!subset(f.diplomes(), Fiche.DIPLOMES)) bad.put("diplomes", "invalid");
        var besoinsOk = Fiche.BESOINS_PAR_SITUATION.getOrDefault(f.situationBeneficiaire(), Set.of());
        if (!subset(f.besoins(), besoinsOk)) bad.put("besoins", "invalid");
        if (f.dateSortie() != null && (f.dateSortie().isAfter(today) || f.dateSortie().getYear() < 1900)) bad.put("dateSortie", "invalid");
        if (f.dateSortie() != null && f.dateAdhesion() != null && f.dateSortie().isBefore(f.dateAdhesion())) bad.put("dateSortie", "before_adhesion");
        if (!bad.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "FICHE_INVALID", bad);
        Fiche clean = new Fiche(txt(f.lieuNaissance(), 120), f.dateAdhesion(), f.rnp(), f.rsu(),
                f.situationSociale(), abandonne ? f.jugementAbandon() : null, f.liensFamiliaux(),
                handicap, handicap ? f.handicapType() : null, handicap ? f.handicapDegre() : null, handicap ? details : null,
                blank(f.niveauScolaire()), f.poursuitEtudes(), f.diplomes() == null ? List.of() : f.diplomes(),
                f.situationBeneficiaire(), f.besoins() == null ? List.of() : f.besoins(),
                f.serviceMilitaire(), f.antecedentsJudiciaires(), soutien, txt(f.propositionsEquipe(), 2000),
                f.sortiRetour(), f.dateSortie(), txt(f.demandeAvantSortie(), 2000),
                orphelin ? f.typeOrphelin() : null, soutien ? f.natureSoutien() : List.of());
        try { return mapper.writeValueAsString(clean); } catch (JsonProcessingException ex) { throw new IllegalStateException(ex); }
    }

    /** Required fiche fields that are missing: ["fiche"] when there is no fiche at all, empty when complete. */
    public List<String> missing(String json, String categoryCode) {
        if (FicheCape.CODE.equals(categoryCode)) return missingCape(json);
        return missing(json);
    }

    private List<String> missingCape(String json) {
        FicheCape f = readCape(json);
        if (f == null) return List.of("fiche");
        List<String> m = new ArrayList<>();
        if (blank(f.numeroDossier()) == null) m.add("numeroDossier");
        if (blank(f.nationalite()) == null) m.add("nationalite");
        if (f.visitesADomicile() == null) m.add("visitesADomicile");
        if (f.dateAccueil() == null) m.add("dateAccueil");
        if (blank(f.situationDifficulte()) == null) m.add("situationDifficulte");
        if (difficultes(f.situationDifficulte()) != null && difficultes(f.situationDifficulte()).contains("AUTRE") && blank(f.situationDifficulteAutre()) == null) m.add("situationDifficulteAutre");
        if (blank(f.situationScolaire()) == null) m.add("situationScolaire");
        if (blank(f.situationFamiliale()) == null) m.add("situationFamiliale");
        if ("AUTRE".equals(f.situationFamiliale()) && blank(f.situationFamilialeAutre()) == null) m.add("situationFamilialeAutre");
        if (blank(f.descriptionPhysique()) == null) m.add("descriptionPhysique");
        if (f.handicap() == null) m.add("handicap");
        else if (f.handicap() && blank(f.typeHandicap()) == null) m.add("typeHandicap");
        if (blank(f.situationProfessionnelle()) == null) m.add("situationProfessionnelle");
        if (f.typePiece() != null && !"SANS".equals(f.typePiece()) && !"CIN".equals(f.typePiece()) && blank(f.numeroPiece()) == null) m.add("numeroPiece");
        return m;
    }

    public List<String> missing(String json) {
        Fiche f = read(json);
        if (f == null) return List.of("fiche");
        List<String> m = new ArrayList<>();
        if (f.dateAdhesion() == null) m.add("dateAdhesion");
        if (f.situationSociale() == null || f.situationSociale().isBlank()) m.add("situationSociale");
        if ("ABANDONNE".equals(f.situationSociale()) && f.jugementAbandon() == null) m.add("jugementAbandon");
        if ("ORPHELIN".equals(f.situationSociale()) && (f.typeOrphelin() == null || f.typeOrphelin().isBlank())) m.add("typeOrphelin");
        if (Boolean.TRUE.equals(f.soutienInsertion()) && (f.natureSoutien() == null || f.natureSoutien().isEmpty())) m.add("natureSoutien");
        if (f.situationBeneficiaire() == null || f.situationBeneficiaire().isBlank()) m.add("situationBeneficiaire");
        if (Boolean.TRUE.equals(f.handicap())) {
            if (f.handicapType() == null || f.handicapType().isBlank()) m.add("handicapType");
            if (f.handicapDegre() == null || f.handicapDegre().isBlank()) m.add("handicapDegre");
        }
        return m;
    }

    public Fiche read(String json) {
        if (json == null || json.isBlank()) return null;
        try { return mapper.readValue(json, Fiche.class); } catch (JsonProcessingException ex) { return null; }
    }

    /** Situations de difficulté : codes séparés par des virgules (choix multiple). Null si vide ou si un code est inconnu. */
    static List<String> difficultes(String raw) {
        if (raw == null || raw.isBlank()) return null;
        List<String> out = new ArrayList<>();
        for (String p : raw.split(",")) {
            String c = p.trim();
            if (!FicheCape.DIFFICULTES.contains(c)) return null;
            if (!out.contains(c)) out.add(c);
        }
        return out;
    }

    private static boolean in(String v, Set<String> allowed) { return v != null && allowed.contains(v); }
    private static boolean subset(List<String> v, Set<String> allowed) { return v == null || (v.size() <= allowed.size() && allowed.containsAll(v)); }
    private static String blank(String s) { return s == null || s.isBlank() ? null : s; }
    private static String txt(String s, int max) {
        if (s == null || s.isBlank()) return null;
        String t = s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }
}
