package ma.entraide.suivi.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.entraide.suivi.domain.Beneficiary;
import ma.entraide.suivi.domain.Etablissement;
import ma.entraide.suivi.domain.SuiviEntry;
import ma.entraide.suivi.repo.BeneficiaryRepository;
import ma.entraide.suivi.repo.EtablissementRepository;
import ma.entraide.suivi.repo.SuiviEntryRepository;
import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

/**
 * Internal orientations of CAPE beneficiaries: the account that sees the target établissement receives them, looks at the beneficiary's fiche and says whether
 * he joined; if so he is assigned to the établissement and stays recorded as "oriented by" the originating CAPE centre.
 */
@Service
public class OrientationService {
    public record Item(Long entryId, Long beneficiaryId, String nomFr, String prenomFr, String nomAr, String prenomAr, LocalDate dateNaissance, String sexe,
                       Long fromEtablissementId, String fromEtablissementNom, Long toEtablissementId, String toEtablissementNom,
                       LocalDate dateOrientation, String motif, String statut, LocalDate dateDecision, String decisionPar, FicheCape ficheCape) {}
    public record Decision(boolean joined) {}

    private final JdbcTemplate jdbc;
    private final SuiviEntryRepository entries;
    private final BeneficiaryRepository beneficiaries;
    private final EtablissementRepository etabs;
    private final Scope scope;
    private final SettingsService settings;
    private final HistoryService history;
    private final AuditService audit;
    private final FicheCodec fiches;
    private final ObjectMapper mapper;

    public OrientationService(JdbcTemplate jdbc, SuiviEntryRepository entries, BeneficiaryRepository beneficiaries, EtablissementRepository etabs, Scope scope,
                              SettingsService settings, HistoryService history, AuditService audit, FicheCodec fiches, ObjectMapper mapper) {
        this.jdbc = jdbc; this.entries = entries; this.beneficiaries = beneficiaries; this.etabs = etabs; this.scope = scope;
        this.settings = settings; this.history = history; this.audit = audit; this.fiches = fiches; this.mapper = mapper;
    }

    private static final String SQL = "select s.id, s.beneficiary_id, s.data, b.nom_fr, b.prenom_fr, b.nom_ar, b.prenom_ar, b.date_naissance, b.sexe, b.etablissement_id, b.fiche "
            + "from suivi_entries s join beneficiaires b on b.id = s.beneficiary_id "
            + "where s.type = 'ORIENTATION' and s.deleted = false and b.statut = 'ACTIF' and JSON_UNQUOTE(JSON_EXTRACT(s.data, '$.orientation')) = 'INTERNE' ";

    /** Orientations addressed to établissements the account sees (statut: EN_ATTENTE, REJOINT, NON_REJOINT or null for all). */
    @Transactional(readOnly = true)
    public List<Item> inbox(AppUserPrincipal me, String statut) {
        var view = scope.of(me);
        List<Item> out = new ArrayList<>();
        Map<Long, Etablissement> cache = new HashMap<>();
        var rows = jdbc.queryForList(SQL + (statut == null || statut.isBlank() ? "" : "and JSON_UNQUOTE(JSON_EXTRACT(s.data, '$.statutOrientation')) = ? ")
                + "order by s.id desc limit 500", statut == null || statut.isBlank() ? new Object[0] : new Object[]{statut});
        for (var r : rows) {
            Map<String, String> d = data((String) r.get("data"));
            Long to = idOf(d.get("etablissementId"));
            if (to == null) continue;
            Etablissement target = cache.computeIfAbsent(to, k -> etabs.findById(k).orElse(null));
            if (target == null || !view.sees(target)) continue;
            Long cur = ((Number) r.get("etablissement_id")).longValue();
            Long from = idOf(d.get("origineId"));
            Etablissement origin = from == null ? null : cache.computeIfAbsent(from, k -> etabs.findById(k).orElse(null));
            if (origin == null) origin = cache.computeIfAbsent(cur, k -> etabs.findById(k).orElse(null));
            String st = d.getOrDefault("statutOrientation", "EN_ATTENTE");
            // the fiche is shown only while the answer is pending (afterwards the beneficiary is in the usual perimeter)
            FicheCape fc = "EN_ATTENTE".equals(st) && origin != null && FicheCodec.appliesCape(origin) ? fiches.readCape((String) r.get("fiche")) : null;
            out.add(new Item(((Number) r.get("id")).longValue(), ((Number) r.get("beneficiary_id")).longValue(), (String) r.get("nom_fr"), (String) r.get("prenom_fr"),
                    (String) r.get("nom_ar"), (String) r.get("prenom_ar"), ((java.sql.Date) r.get("date_naissance")).toLocalDate(), (String) r.get("sexe"),
                    origin == null ? null : origin.getId(), origin == null ? null : origin.getNomAr(), to, target.getNomAr(),
                    date(d.get("dateOrientation")), d.get("motif"), st, date(d.get("dateDecision")), d.get("decisionPar"), fc));
        }
        return out;
    }

    @Transactional(readOnly = true)
    public long pending(AppUserPrincipal me) { return inbox(me, "EN_ATTENTE").size(); }

    @Transactional
    public Item decide(AppUserPrincipal me, Long entryId, Decision dec) {
        if (!Scope.canWrite(me)) throw new ApiException(HttpStatus.FORBIDDEN, "READ_ONLY");
        if (Scope.isProvince(me) && !settings.provinceEntryOpen()) throw new ApiException(HttpStatus.FORBIDDEN, "ENTRY_FROZEN");
        SuiviEntry e = entries.findById(entryId).filter(x -> !x.isDeleted() && "ORIENTATION".equals(x.getType())).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
        Map<String, String> d = data(e.getData());
        Etablissement target = Optional.ofNullable(idOf(d.get("etablissementId"))).flatMap(etabs::findById).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
        if (!"INTERNE".equals(d.get("orientation")) || !scope.of(me).sees(target)) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        if (!"EN_ATTENTE".equals(d.getOrDefault("statutOrientation", "EN_ATTENTE"))) throw new ApiException(HttpStatus.CONFLICT, "ORIENTATION_DECIDED");
        Beneficiary b = beneficiaries.findById(e.getBeneficiary().getId()).filter(x -> "ACTIF".equals(x.getStatut())).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
        if (!target.isActif()) throw new ApiException(HttpStatus.CONFLICT, "ETAB_INACTIVE");
        Etablissement old = b.getEtablissement();
        if (dec.joined()) {
            if (old.getId().equals(target.getId())) throw new ApiException(HttpStatus.CONFLICT, "ORIENTATION_DECIDED");
            String oldFiche = b.getFiche();
            b.setEtablissement(target);
            // a CAPE fiche stays; any other category starts without fiche (to be completed), the CAPE one is kept in the assignment history
            if (!FicheCodec.appliesCape(target)) b.setFiche(null);
            b.setOrientePar(old);
            b.setOrienteLe(LocalDate.now());
            b.setUpdatedBy(me.email());
            history.transfer(b, old, oldFiche, target, me);
            audit.log(me.email(), "BENEFICIARY_TRANSFERRED", "Beneficiary", b.getId(), old.getId() + " -> " + target.getId() + " (orientation)");
        }
        d.put("statutOrientation", dec.joined() ? "REJOINT" : "NON_REJOINT");
        d.put("dateDecision", LocalDate.now().toString());
        d.put("decisionPar", me.email());
        try { e.setData(mapper.writeValueAsString(d)); } catch (Exception ex) { throw new IllegalStateException(ex); }
        e.setUpdatedBy(me.email());
        audit.log(me.email(), dec.joined() ? "ORIENTATION_JOINED" : "ORIENTATION_NOT_JOINED", "Beneficiary", b.getId(), "#" + e.getId());
        entries.flush(); beneficiaries.flush();
        return inboxOne(me, entryId);
    }

    private Item inboxOne(AppUserPrincipal me, Long entryId) {
        return inbox(me, null).stream().filter(i -> i.entryId().equals(entryId)).findFirst().orElse(null);
    }

    private Map<String, String> data(String json) {
        try { return new LinkedHashMap<>(mapper.readValue(json, new TypeReference<LinkedHashMap<String, String>>() {})); } catch (Exception ex) { return new LinkedHashMap<>(); }
    }
    private static Long idOf(String s) { try { return s == null ? null : Long.valueOf(s.trim()); } catch (NumberFormatException ex) { return null; } }
    private static LocalDate date(String s) { try { return s == null ? null : LocalDate.parse(s); } catch (Exception ex) { return null; } }
}
