package ma.entraide.suivi.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.entraide.suivi.domain.Beneficiary;
import ma.entraide.suivi.domain.Role;
import ma.entraide.suivi.domain.SuiviEntry;
import ma.entraide.suivi.domain.SuiviFile;
import ma.entraide.suivi.repo.BeneficiaryRepository;
import ma.entraide.suivi.repo.SuiviEntryRepository;
import ma.entraide.suivi.repo.SuiviFileRepository;
import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.web.ApiException;
import ma.entraide.suivi.web.Dtos.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Follow-up sub-folders of CAPE beneficiaries. Reading follows the perimeter (province / region / national, regions read-only);
 * writing is for the beneficiary's province account (unless the admin froze province entry) and the admin.
 */
@Service
public class SuiviService {
    private static final int MAX_VALUE = 4000;
    private static final int MAX_FILES_PER_ENTRY = 5;

    private final BeneficiaryRepository beneficiaries;
    private final SuiviEntryRepository entries;
    private final SuiviFileRepository files;
    private final Scope scope;
    private final SettingsService settings;
    private final AuditService audit;
    private final FileStorage storage;
    private final ObjectMapper mapper;
    private final HistoryService history;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;

    public SuiviService(org.springframework.jdbc.core.JdbcTemplate jdbc, BeneficiaryRepository beneficiaries, SuiviEntryRepository entries, SuiviFileRepository files, Scope scope,
                        SettingsService settings, AuditService audit, FileStorage storage, ObjectMapper mapper, HistoryService history) {
        this.jdbc = jdbc; this.beneficiaries = beneficiaries; this.entries = entries; this.files = files; this.scope = scope;
        this.settings = settings; this.audit = audit; this.storage = storage; this.mapper = mapper; this.history = history;
    }

    @Transactional(readOnly = true)
    public Map<String, Long> counts(AppUserPrincipal me, Long beneficiaryId) {
        readable(me, beneficiaryId);
        Map<String, Long> m = new LinkedHashMap<>();
        for (SuiviType t : SuiviType.values()) m.put(t.name(), 0L);
        for (Object[] r : entries.countByType(beneficiaryId)) m.put((String) r[0], ((Number) r[1]).longValue());
        return m;
    }

    @Transactional(readOnly = true)
    public List<SuiviEntryDto> list(AppUserPrincipal me, Long beneficiaryId, SuiviType type) {
        readable(me, beneficiaryId);
        List<SuiviEntry> list = entries.findActive(beneficiaryId, type.name());
        Map<Long, List<SuiviFile>> byEntry = list.isEmpty() ? Map.of() : files
                .findByEntryIdInAndDeletedFalseOrderByIdAsc(list.stream().map(SuiviEntry::getId).toList())
                .stream().collect(Collectors.groupingBy(f -> f.getEntry().getId()));
        return list.stream().map(e -> toDto(e, byEntry.getOrDefault(e.getId(), List.of()))).toList();
    }

    @Transactional
    public SuiviEntryDto create(AppUserPrincipal me, Long beneficiaryId, SuiviType type, SuiviRequest r) {
        Beneficiary b = writableCape(me, beneficiaryId);
        SuiviEntry e = new SuiviEntry();
        e.setBeneficiary(b);
        e.setType(type.name());
        e.setCreatedBy(me.email());
        apply(e, type, r, me);
        entries.save(e);
        audit.log(me.email(), "SUIVI_CREATED", "Beneficiary", beneficiaryId, type.name() + " #" + e.getId());
        return toDto(e, List.of());
    }

    @Transactional
    public SuiviEntryDto update(AppUserPrincipal me, Long entryId, SuiviRequest r) {
        SuiviEntry e = entry(entryId);
        writableCape(me, e.getBeneficiary().getId());
        apply(e, SuiviType.valueOf(e.getType()), r, me);
        audit.log(me.email(), "SUIVI_UPDATED", "Beneficiary", e.getBeneficiary().getId(), e.getType() + " #" + e.getId());
        return toDto(e, files.findByEntryIdInAndDeletedFalseOrderByIdAsc(List.of(e.getId())));
    }

    @Transactional
    public void delete(AppUserPrincipal me, Long entryId) {
        SuiviEntry e = entry(entryId);
        writableCape(me, e.getBeneficiary().getId());
        if ("ORIENTATION".equals(e.getType()) && e.getData() != null && e.getData().contains("\"REJOINT\"")) throw new ApiException(HttpStatus.CONFLICT, "ORIENTATION_DECIDED");
        e.setDeleted(true);
        e.setUpdatedBy(me.email());
        audit.log(me.email(), "SUIVI_DELETED", "Beneficiary", e.getBeneficiary().getId(), e.getType() + " #" + e.getId());
    }

    @Transactional
    public SuiviFileDto addFile(AppUserPrincipal me, Long entryId, MultipartFile upload) {
        SuiviEntry e = entry(entryId);
        writableCape(me, e.getBeneficiary().getId());
        if (!SuiviType.valueOf(e.getType()).files) throw new ApiException(HttpStatus.BAD_REQUEST, "SUIVI_NO_FILES");
        if (files.countByEntryIdAndDeletedFalse(entryId) >= MAX_FILES_PER_ENTRY) throw new ApiException(HttpStatus.CONFLICT, "SUIVI_TOO_MANY_FILES");
        var st = storage.save(upload);
        SuiviFile f = new SuiviFile();
        f.setEntry(e);
        f.setOriginalName(cleanName(upload.getOriginalFilename()));
        f.setContentType(st.contentType());
        f.setSizeBytes(st.size());
        f.setStorageName(st.storageName());
        f.setCreatedBy(me.email());
        files.save(f);
        audit.log(me.email(), "SUIVI_FILE_ADDED", "Beneficiary", e.getBeneficiary().getId(), e.getType() + " #" + e.getId() + " : " + f.getOriginalName());
        return toDto(f);
    }

    @Transactional
    public void deleteFile(AppUserPrincipal me, Long fileId) {
        SuiviFile f = file(fileId);
        writableCape(me, f.getEntry().getBeneficiary().getId());
        f.setDeleted(true); // the file stays on disk (backups, audit); it is just no longer reachable
        audit.log(me.email(), "SUIVI_FILE_DELETED", "Beneficiary", f.getEntry().getBeneficiary().getId(), f.getOriginalName());
    }

    public record Download(Path path, String name, String contentType, long size) {}

    @Transactional
    public Download download(AppUserPrincipal me, Long fileId) {
        SuiviFile f = file(fileId);
        readable(me, f.getEntry().getBeneficiary().getId());
        audit.log(me.email(), "SUIVI_FILE_DOWNLOAD", "Beneficiary", f.getEntry().getBeneficiary().getId(), f.getOriginalName());
        return new Download(storage.resolve(f.getStorageName()), f.getOriginalName(), f.getContentType(), f.getSizeBytes());
    }

    // ---- helpers

    private SuiviEntry entry(Long id) {
        return entries.findById(id).filter(e -> !e.isDeleted()).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
    }

    private SuiviFile file(Long id) {
        return files.findById(id).filter(f -> !f.isDeleted() && !f.getEntry().isDeleted()).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
    }

    /** Reading: in the caller's perimeter, and the beneficiary is or ever was in a CAPE centre (the suivi stays readable after a transfer). */
    private Beneficiary readable(AppUserPrincipal me, Long beneficiaryId) {
        Beneficiary b = beneficiaries.findById(beneficiaryId).filter(x -> "ACTIF".equals(x.getStatut()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
        if (!Scope.seesSuivi(me) || !scope.of(me).sees(b.getEtablissement())) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        if (!FicheCodec.appliesCape(b.getEtablissement()) && !history.hadCape(beneficiaryId)) throw new ApiException(HttpStatus.BAD_REQUEST, "SUIVI_NOT_AVAILABLE");
        return b;
    }

    /** Writing: only while the beneficiary is currently in a CAPE centre; a former CAPE beneficiary's suivi is frozen. */
    private Beneficiary visibleCape(AppUserPrincipal me, Long beneficiaryId) {
        Beneficiary b = readable(me, beneficiaryId);
        if (!FicheCodec.appliesCape(b.getEtablissement())) throw new ApiException(HttpStatus.BAD_REQUEST, "SUIVI_READ_ONLY");
        return b;
    }

    private Beneficiary writableCape(AppUserPrincipal me, Long beneficiaryId) {
        Beneficiary b = visibleCape(me, beneficiaryId);
        if (!Scope.canWrite(me)) throw new ApiException(HttpStatus.FORBIDDEN, "READ_ONLY");
        if (Scope.isProvince(me) && !settings.provinceEntryOpen()) throw new ApiException(HttpStatus.FORBIDDEN, "ENTRY_FROZEN");
        return b;
    }

    /** Keeps only the keys of the type, trims, validates dates; at least one value is required. */
    private void apply(SuiviEntry e, SuiviType type, SuiviRequest r, AppUserPrincipal me) {
        Map<String, String> clean = new LinkedHashMap<>();
        Map<String, String> bad = new LinkedHashMap<>();
        Map<String, String> in = r == null || r.data() == null ? Map.of() : r.data();
        for (String k : type.keys) {
            String v = in.get(k);
            if (v == null || v.isBlank()) continue;
            v = v.trim();
            if (v.length() > MAX_VALUE) v = v.substring(0, MAX_VALUE);
            if (type.dateKeys.contains(k)) {
                try {
                    LocalDate d = LocalDate.parse(v);
                    if (d.getYear() < 1900 || d.isAfter(LocalDate.now())) bad.put(k, "invalid");
                } catch (DateTimeParseException ex) { bad.put(k, "invalid"); }
            }
            var allowed = type.options().get(k);
            if (allowed != null && !allowed.contains(v)) bad.put(k, "invalid");
            if (k.equals("emailAccompagnement") && !v.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) bad.put(k, "invalid");
            clean.put(k, v);
        }
        if (type == SuiviType.PRESTATION) prestation(e, clean, bad);
        if (type == SuiviType.ORIENTATION) orientation(e, clean, bad);
        if (type == SuiviType.MEDICAL) {
            if ("HANDICAP".equals(clean.get("situationMedicale"))) { if (!clean.containsKey("typeHandicap")) bad.put("typeHandicap", "required"); }
            else clean.remove("typeHandicap");
        }
        if (!bad.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "SUIVI_INVALID", bad);
        if (clean.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "SUIVI_EMPTY");
        try { e.setData(mapper.writeValueAsString(clean)); } catch (JsonProcessingException ex) { throw new IllegalStateException(ex); }
        e.setEntryDate(type.mainDateKey != null && clean.containsKey(type.mainDateKey) ? LocalDate.parse(clean.get(type.mainDateKey)) : null);
        e.setUpdatedBy(me.email());
    }

    /** Établissement (any of the beneficiary's province), programme and prestation (linked to that établissement) are required; names are stored with the entry. */
    private void prestation(SuiviEntry e, Map<String, String> clean, Map<String, String> bad) {
        for (String k : List.of("etablissementNom", "etablissementNomFr", "programmeNomFr", "programmeNomAr", "prestationNomFr", "prestationNomAr")) clean.remove(k);
        Long provinceId = e.getBeneficiary().getEtablissement().getProvince().getId();
        Long etab = e.getBeneficiary().getEtablissement().getId(), prog = idOf(clean.get("programmeId")), prest = idOf(clean.get("prestationId"));
        if (prog == null) bad.put("programmeId", "required");
        if (prest == null) bad.put("prestationId", "required");
        if (prog == null || prest == null) return;
        if (!clean.containsKey("dateDebut")) bad.put("dateDebut", "required");
        var rows = jdbc.queryForList("select et.nom_ar ea, et.nom_fr ef, pg.nom_fr pf, pg.nom_ar pa, pt.nom_fr tf, pt.nom_ar ta from etablissements et "
                + "join associations a on a.id = et.association_id "
                + "join etablissement_programmes ep on ep.etablissement_id = et.id and ep.programme_id = ? join programmes pg on pg.id = ep.programme_id "
                + "join etablissement_prestations es on es.etablissement_id = et.id and es.prestation_id = ? join prestations pt on pt.id = es.prestation_id and pt.programme_id = pg.id "
                + "join categories cg on cg.id = et.category_id and cg.code = 'cape' "
                + "where et.id = ? and a.province_id = ? and et.actif = true", prog, prest, etab, provinceId);
        if (rows.isEmpty()) { bad.put("prestationId", "invalid"); return; }
        var r = rows.get(0);
        clean.put("etablissementId", String.valueOf(etab)); clean.put("programmeId", String.valueOf(prog)); clean.put("prestationId", String.valueOf(prest));
        clean.put("etablissementNom", String.valueOf(r.get("ea"))); clean.put("etablissementNomFr", String.valueOf(r.get("ef") == null ? r.get("ea") : r.get("ef")));
        clean.put("programmeNomFr", String.valueOf(r.get("pf"))); clean.put("programmeNomAr", String.valueOf(r.get("pa") == null ? r.get("pf") : r.get("pa")));
        clean.put("prestationNomFr", String.valueOf(r.get("tf"))); clean.put("prestationNomAr", String.valueOf(r.get("ta") == null ? r.get("tf") : r.get("ta")));
    }

    private static final List<String> ORIENTATION_SERVER_KEYS = List.of("etablissementNom", "etablissementNomFr", "origineId", "statutOrientation", "dateDecision", "decisionPar");

    /**
     * INTERNE: an active établissement of the beneficiary's province (not the current one), the answer (statutOrientation) comes later from the receiving account;
     * EXTERNE: free text structure. Server-managed keys are never taken from the browser.
     */
    private void orientation(SuiviEntry e, Map<String, String> clean, Map<String, String> bad) {
        Map<String, String> old = Map.of();
        if (e.getData() != null) { try { old = mapper.readValue(e.getData(), new TypeReference<LinkedHashMap<String, String>>() {}); } catch (Exception ex) { old = Map.of(); } }
        String oldStatut = old.get("statutOrientation");
        if (e.getId() != null && ("REJOINT".equals(oldStatut) || "NON_REJOINT".equals(oldStatut))) throw new ApiException(HttpStatus.CONFLICT, "ORIENTATION_DECIDED");
        for (String k : ORIENTATION_SERVER_KEYS) clean.remove(k);
        String type = clean.get("orientation");
        if (type == null) { bad.put("orientation", "required"); return; }
        if (!clean.containsKey("dateOrientation")) bad.put("dateOrientation", "required");
        if ("EXTERNE".equals(type)) {
            clean.remove("etablissementId");
            if (!clean.containsKey("structureExterne")) bad.put("structureExterne", "required");
            return;
        }
        clean.remove("structureExterne");
        Long etab = idOf(clean.get("etablissementId"));
        if (etab == null) { bad.put("etablissementId", "required"); return; }
        var current = e.getBeneficiary().getEtablissement();
        if (etab.equals(current.getId())) { bad.put("etablissementId", "invalid"); return; }
        var rows = jdbc.queryForList("select et.nom_ar, et.nom_fr from etablissements et join associations a on a.id = et.association_id where et.id = ? and a.province_id = ? and et.actif = true",
                etab, current.getProvince().getId());
        if (rows.isEmpty()) { bad.put("etablissementId", "invalid"); return; }
        clean.put("etablissementId", String.valueOf(etab));
        clean.put("etablissementNom", String.valueOf(rows.get(0).get("nom_ar")));
        clean.put("etablissementNomFr", String.valueOf(rows.get(0).get("nom_fr") == null ? rows.get(0).get("nom_ar") : rows.get(0).get("nom_fr")));
        clean.put("statutOrientation", oldStatut != null ? oldStatut : "EN_ATTENTE");
        clean.put("origineId", old.getOrDefault("origineId", String.valueOf(current.getId())));
        for (String k : List.of("dateDecision", "decisionPar")) if (old.containsKey(k)) clean.put(k, old.get(k));
    }

    private static Long idOf(String s) {
        try { return s == null ? null : Long.valueOf(s.trim()); } catch (NumberFormatException ex) { return null; }
    }

    public record PrestationOption(Long id, String nomFr, String nomAr) {}
    public record ProgrammeOption(Long id, String nomFr, String nomAr, List<PrestationOption> prestations) {}
    public record EtabOption(Long id, String nomAr, String nomFr, String associationNom, List<ProgrammeOption> programmes) {}

    /** Active établissements of the beneficiary's province, except the one he is in: targets of an orientation. */
    @Transactional(readOnly = true)
    public List<EtabOption> orientationOptions(AppUserPrincipal me, Long beneficiaryId) {
        Beneficiary b = readable(me, beneficiaryId);
        return jdbc.query("select et.id, et.nom_ar, et.nom_fr, a.nom_ar from etablissements et join associations a on a.id = et.association_id "
                + "where a.province_id = ? and et.actif = true and et.id <> ? order by a.nom_ar, et.nom_ar",
                (rs, i) -> new EtabOption(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), List.of()),
                b.getEtablissement().getProvince().getId(), b.getEtablissement().getId());
    }

    /** Active CAPE centres of the beneficiary's province with their programmes and prestations (the prestations delivered by CAPE). */
    @Transactional(readOnly = true)
    public List<EtabOption> prestationOptions(AppUserPrincipal me, Long beneficiaryId) {
        Beneficiary b = readable(me, beneficiaryId);
        Long provinceId = b.getEtablissement().getProvince().getId();
        Map<Long, Map<Long, List<PrestationOption>>> links = new HashMap<>(); // etab -> programme -> prestations
        Map<Long, ProgrammeOption> progs = new HashMap<>();
        jdbc.query("select ep.etablissement_id, pg.id, pg.nom_fr, pg.nom_ar from etablissement_programmes ep join programmes pg on pg.id = ep.programme_id "
                + "join etablissements et on et.id = ep.etablissement_id join associations a on a.id = et.association_id where a.province_id = ? and pg.actif = true order by pg.nom_fr",
                rs -> { links.computeIfAbsent(rs.getLong(1), k -> new LinkedHashMap<>()).put(rs.getLong(2), new ArrayList<>());
                        progs.put(rs.getLong(2), new ProgrammeOption(rs.getLong(2), rs.getString(3), rs.getString(4), null)); }, provinceId);
        jdbc.query("select es.etablissement_id, pt.programme_id, pt.id, pt.nom_fr, pt.nom_ar from etablissement_prestations es join prestations pt on pt.id = es.prestation_id "
                + "join etablissements et on et.id = es.etablissement_id join associations a on a.id = et.association_id where a.province_id = ? and pt.actif = true order by pt.nom_fr",
                rs -> { var m = links.get(rs.getLong(1)); if (m != null && m.containsKey(rs.getLong(2))) m.get(rs.getLong(2)).add(new PrestationOption(rs.getLong(3), rs.getString(4), rs.getString(5))); }, provinceId);
        return jdbc.query("select et.id, et.nom_ar, et.nom_fr, a.nom_ar from etablissements et join associations a on a.id = et.association_id "
                + "join categories cg on cg.id = et.category_id and cg.code = 'cape' "
                + "where a.province_id = ? and et.actif = true and et.id = ? order by a.nom_ar, et.nom_ar", (rs, i) -> {
                    List<ProgrammeOption> list = new ArrayList<>();
                    links.getOrDefault(rs.getLong(1), Map.of()).forEach((pid, prests) -> { if (!prests.isEmpty()) { var p = progs.get(pid); list.add(new ProgrammeOption(p.id(), p.nomFr(), p.nomAr(), prests)); } });
                    return new EtabOption(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), list);
                }, provinceId, b.getEtablissement().getId());
    }

    private SuiviEntryDto toDto(SuiviEntry e, List<SuiviFile> fs) {
        Map<String, String> data;
        try { data = mapper.readValue(e.getData(), new TypeReference<LinkedHashMap<String, String>>() {}); } catch (Exception ex) { data = Map.of(); }
        return new SuiviEntryDto(e.getId(), e.getType(), e.getEntryDate(), data, fs.stream().map(this::toDto).toList(),
                e.getCreatedAt(), e.getCreatedBy(), e.getUpdatedAt(), e.getUpdatedBy());
    }

    private SuiviFileDto toDto(SuiviFile f) { return new SuiviFileDto(f.getId(), f.getOriginalName(), f.getContentType(), f.getSizeBytes(), f.getCreatedAt()); }

    private static String cleanName(String n) {
        if (n == null || n.isBlank()) return "document";
        String base = n.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\"<>|:*?]", "_").trim();
        if (base.isEmpty()) return "document";
        return base.length() > 120 ? base.substring(base.length() - 120) : base;
    }
}
