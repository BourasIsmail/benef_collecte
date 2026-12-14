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
        return e.getCategory() != null && Fiche.CATEGORIES.contains(e.getCategory().getCode());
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

    private static boolean in(String v, Set<String> allowed) { return v != null && allowed.contains(v); }
    private static boolean subset(List<String> v, Set<String> allowed) { return v == null || (v.size() <= allowed.size() && allowed.containsAll(v)); }
    private static String blank(String s) { return s == null || s.isBlank() ? null : s; }
    private static String txt(String s, int max) {
        if (s == null || s.isBlank()) return null;
        String t = s.trim();
        return t.length() > max ? t.substring(0, max) : t;
    }
}
