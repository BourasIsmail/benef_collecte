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
        if (!bad.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "SUIVI_INVALID", bad);
        if (clean.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "SUIVI_EMPTY");
        try { e.setData(mapper.writeValueAsString(clean)); } catch (JsonProcessingException ex) { throw new IllegalStateException(ex); }
        e.setEntryDate(type.mainDateKey != null && clean.containsKey(type.mainDateKey) ? LocalDate.parse(clean.get(type.mainDateKey)) : null);
        e.setUpdatedBy(me.email());
    }

    /** Programme and prestation are required, must belong together and to the category of the beneficiary's centre; their names are stored with the entry. */
    private void prestation(SuiviEntry e, Map<String, String> clean, Map<String, String> bad) {
        for (String k : List.of("programmeNomFr", "programmeNomAr", "prestationNomFr", "prestationNomAr")) clean.remove(k);
        Long catId = e.getBeneficiary().getEtablissement().getCategory().getId();
        Long prog = idOf(clean.get("programmeId")), prest = idOf(clean.get("prestationId"));
        if (prog == null) bad.put("programmeId", "required");
        if (prest == null) bad.put("prestationId", "required");
        if (prog == null || prest == null) return;
        var rows = jdbc.queryForList("select pg.nom_fr pf, pg.nom_ar pa, pt.nom_fr tf, pt.nom_ar ta from prestations pt join programmes pg on pg.id = pt.programme_id "
                + "where pt.id = ? and pg.id = ? and pg.category_id = ?", prest, prog, catId);
        if (rows.isEmpty()) { bad.put("prestationId", "invalid"); return; }
        var r = rows.get(0);
        clean.put("programmeId", String.valueOf(prog)); clean.put("prestationId", String.valueOf(prest));
        clean.put("programmeNomFr", String.valueOf(r.get("pf"))); clean.put("programmeNomAr", String.valueOf(r.get("pa") == null ? r.get("pf") : r.get("pa")));
        clean.put("prestationNomFr", String.valueOf(r.get("tf"))); clean.put("prestationNomAr", String.valueOf(r.get("ta") == null ? r.get("tf") : r.get("ta")));
    }

    private static Long idOf(String s) {
        try { return s == null ? null : Long.valueOf(s.trim()); } catch (NumberFormatException ex) { return null; }
    }

    public record PrestationOption(Long id, String nomFr, String nomAr) {}
    public record ProgrammeOption(Long id, String nomFr, String nomAr, List<PrestationOption> prestations) {}

    /** Active programmes (with their prestations) of the category of the beneficiary's centre, for the prestation form. */
    @Transactional(readOnly = true)
    public List<ProgrammeOption> prestationOptions(AppUserPrincipal me, Long beneficiaryId) {
        Beneficiary b = readable(me, beneficiaryId);
        Long catId = b.getEtablissement().getCategory().getId();
        Map<Long, List<PrestationOption>> byProg = new HashMap<>();
        jdbc.query("select pt.id, pt.programme_id, pt.nom_fr, pt.nom_ar from prestations pt join programmes pg on pg.id = pt.programme_id "
                + "where pt.actif = true and pg.actif = true and pg.category_id = ? order by pt.nom_fr",
                rs -> { byProg.computeIfAbsent(rs.getLong(2), k -> new ArrayList<>()).add(new PrestationOption(rs.getLong(1), rs.getString(3), rs.getString(4))); }, catId);
        return jdbc.query("select id, nom_fr, nom_ar from programmes where actif = true and category_id = ? order by nom_fr",
                (rs, i) -> new ProgrammeOption(rs.getLong(1), rs.getString(2), rs.getString(3), byProg.getOrDefault(rs.getLong(1), List.of())), catId)
                .stream().filter(p -> !p.prestations().isEmpty()).toList();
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
