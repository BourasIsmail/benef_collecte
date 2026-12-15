package ma.entraide.suivi.service;

import ma.entraide.suivi.domain.Etablissement;
import ma.entraide.suivi.domain.Role;
import ma.entraide.suivi.repo.EtablissementRepository;
import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Subventions (one per établissement and year) and audits (several per établissement: recommendation + attachments).
 * Read: everybody in the perimeter. Write: ADMIN and the province of the établissement (blocked while province entry is frozen).
 */
@Service
public class EtabExtrasService {
    public record SubventionDto(Long id, int annee, BigDecimal montant, LocalDateTime createdAt, String createdBy, LocalDateTime updatedAt, String updatedBy) {}
    public record SubventionRequest(Integer annee, BigDecimal montant) {}
    public record AuditFileDto(Long id, String name, String contentType, long size, LocalDateTime createdAt) {}
    public record AuditDto(Long id, String recommandation, List<AuditFileDto> files, LocalDateTime createdAt, String createdBy, LocalDateTime updatedAt, String updatedBy) {}
    public record AuditRequest(String recommandation) {}
    public record Download(Path path, String name, String contentType, long size) {}

    private static final int MAX_FILES = 5;
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999.99");

    private final JdbcTemplate jdbc;
    private final EtablissementRepository etablissements;
    private final Scope scope;
    private final SettingsService settings;
    private final AuditService audit;
    private final FileStorage storage;

    public EtabExtrasService(JdbcTemplate jdbc, EtablissementRepository etablissements, Scope scope, SettingsService settings, AuditService audit, FileStorage storage) {
        this.jdbc = jdbc; this.etablissements = etablissements; this.scope = scope; this.settings = settings; this.audit = audit; this.storage = storage;
    }

    // ---- access

    private Etablissement readable(AppUserPrincipal me, Long etabId) {
        Etablissement e = etablissements.findWithRefs(etabId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
        if (!scope.of(me).contains(e.getProvince().getId())) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        return e;
    }

    private Etablissement writable(AppUserPrincipal me, Long etabId) {
        Etablissement e = readable(me, etabId);
        if (!Scope.canWrite(me)) throw new ApiException(HttpStatus.FORBIDDEN, "READ_ONLY");
        if (me.role() == Role.PROVINCE && !settings.provinceEntryOpen()) throw new ApiException(HttpStatus.FORBIDDEN, "ENTRY_FROZEN");
        return e;
    }

    private Long etabOfSubvention(Long id) {
        List<Long> r = jdbc.queryForList("select etablissement_id from etablissement_subventions where id = ?", Long.class, id);
        if (r.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        return r.get(0);
    }

    private Long etabOfAudit(Long id) {
        List<Long> r = jdbc.queryForList("select etablissement_id from etablissement_audits where id = ? and deleted = false", Long.class, id);
        if (r.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        return r.get(0);
    }

    private static LocalDateTime ts(Timestamp t) { return t == null ? null : t.toLocalDateTime(); }

    // ---- subventions

    @Transactional(readOnly = true)
    public List<SubventionDto> subventions(AppUserPrincipal me, Long etabId) {
        readable(me, etabId);
        return jdbc.query("select id, annee, montant, created_at, created_by, updated_at, updated_by from etablissement_subventions where etablissement_id = ? order by annee desc",
                (rs, i) -> new SubventionDto(rs.getLong(1), rs.getInt(2), rs.getBigDecimal(3), ts(rs.getTimestamp(4)), rs.getString(5), ts(rs.getTimestamp(6)), rs.getString(7)), etabId);
    }

    @Transactional
    public void createSubvention(AppUserPrincipal me, Long etabId, SubventionRequest r) {
        writable(me, etabId);
        check(r);
        if (jdbc.queryForObject("select count(*) from etablissement_subventions where etablissement_id = ? and annee = ?", Integer.class, etabId, r.annee()) > 0)
            throw new ApiException(HttpStatus.CONFLICT, "SUBVENTION_EXISTS");
        LocalDateTime now = LocalDateTime.now();
        jdbc.update("insert into etablissement_subventions (etablissement_id, annee, montant, created_at, created_by, updated_at, updated_by) values (?,?,?,?,?,?,?)",
                etabId, r.annee(), r.montant(), now, me.email(), now, me.email());
        audit.log(me.email(), "SUBVENTION_CREATED", "Etablissement", etabId, r.annee() + " : " + r.montant());
    }

    @Transactional
    public void updateSubvention(AppUserPrincipal me, Long id, SubventionRequest r) {
        Long etabId = etabOfSubvention(id);
        writable(me, etabId);
        check(r);
        if (jdbc.queryForObject("select count(*) from etablissement_subventions where etablissement_id = ? and annee = ? and id <> ?", Integer.class, etabId, r.annee(), id) > 0)
            throw new ApiException(HttpStatus.CONFLICT, "SUBVENTION_EXISTS");
        jdbc.update("update etablissement_subventions set annee = ?, montant = ?, updated_at = ?, updated_by = ? where id = ?", r.annee(), r.montant(), LocalDateTime.now(), me.email(), id);
        audit.log(me.email(), "SUBVENTION_UPDATED", "Etablissement", etabId, r.annee() + " : " + r.montant());
    }

    @Transactional
    public void deleteSubvention(AppUserPrincipal me, Long id) {
        Long etabId = etabOfSubvention(id);
        writable(me, etabId);
        jdbc.update("delete from etablissement_subventions where id = ?", id);
        audit.log(me.email(), "SUBVENTION_DELETED", "Etablissement", etabId, "#" + id);
    }

    private static void check(SubventionRequest r) {
        Map<String, String> bad = new LinkedHashMap<>();
        if (r == null || r.annee() == null || r.annee() < 1990 || r.annee() > LocalDate.now().getYear() + 1) bad.put("annee", "invalid");
        if (r == null || r.montant() == null || r.montant().signum() < 0 || r.montant().compareTo(MAX_AMOUNT) > 0 || r.montant().scale() > 2) bad.put("montant", "invalid");
        if (!bad.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "SUBVENTION_INVALID", bad);
    }

    // ---- audits

    @Transactional(readOnly = true)
    public List<AuditDto> audits(AppUserPrincipal me, Long etabId) {
        readable(me, etabId);
        Map<Long, List<AuditFileDto>> files = new HashMap<>();
        jdbc.query("select f.id, f.audit_id, f.original_name, f.content_type, f.size_bytes, f.created_at from etablissement_audit_files f join etablissement_audits a on a.id = f.audit_id "
                + "where a.etablissement_id = ? and a.deleted = false and f.deleted = false order by f.id",
                rs -> { files.computeIfAbsent(rs.getLong(2), k -> new ArrayList<>()).add(new AuditFileDto(rs.getLong(1), rs.getString(3), rs.getString(4), rs.getLong(5), ts(rs.getTimestamp(6)))); }, etabId);
        return jdbc.query("select id, recommandation, created_at, created_by, updated_at, updated_by from etablissement_audits where etablissement_id = ? and deleted = false order by created_at desc, id desc",
                (rs, i) -> new AuditDto(rs.getLong(1), rs.getString(2), files.getOrDefault(rs.getLong(1), List.of()), ts(rs.getTimestamp(3)), rs.getString(4), ts(rs.getTimestamp(5)), rs.getString(6)), etabId);
    }

    @Transactional
    public Long createAudit(AppUserPrincipal me, Long etabId, AuditRequest r) {
        writable(me, etabId);
        String rec = recommandation(r);
        LocalDateTime now = LocalDateTime.now();
        Long id = insert("insert into etablissement_audits (etablissement_id, recommandation, deleted, created_at, created_by, updated_at, updated_by) values (?,?,false,?,?,?,?)",
                etabId, rec, now, me.email(), now, me.email());
        audit.log(me.email(), "ETAB_AUDIT_CREATED", "Etablissement", etabId, "#" + id);
        return id;
    }

    @Transactional
    public void updateAudit(AppUserPrincipal me, Long id, AuditRequest r) {
        Long etabId = etabOfAudit(id);
        writable(me, etabId);
        jdbc.update("update etablissement_audits set recommandation = ?, updated_at = ?, updated_by = ? where id = ?", recommandation(r), LocalDateTime.now(), me.email(), id);
        audit.log(me.email(), "ETAB_AUDIT_UPDATED", "Etablissement", etabId, "#" + id);
    }

    @Transactional
    public void deleteAudit(AppUserPrincipal me, Long id) {
        Long etabId = etabOfAudit(id);
        writable(me, etabId);
        jdbc.update("update etablissement_audits set deleted = true, updated_at = ?, updated_by = ? where id = ?", LocalDateTime.now(), me.email(), id);
        audit.log(me.email(), "ETAB_AUDIT_DELETED", "Etablissement", etabId, "#" + id);
    }

    @Transactional
    public AuditFileDto addAuditFile(AppUserPrincipal me, Long auditId, MultipartFile upload) {
        Long etabId = etabOfAudit(auditId);
        writable(me, etabId);
        if (jdbc.queryForObject("select count(*) from etablissement_audit_files where audit_id = ? and deleted = false", Integer.class, auditId) >= MAX_FILES)
            throw new ApiException(HttpStatus.CONFLICT, "SUIVI_TOO_MANY_FILES");
        var st = storage.save(upload);
        String name = cleanName(upload.getOriginalFilename());
        LocalDateTime now = LocalDateTime.now();
        Long id = insert("insert into etablissement_audit_files (audit_id, original_name, content_type, size_bytes, storage_name, deleted, created_at, created_by) values (?,?,?,?,?,false,?,?)",
                auditId, name, st.contentType(), st.size(), st.storageName(), now, me.email());
        audit.log(me.email(), "ETAB_AUDIT_FILE_ADDED", "Etablissement", etabId, "#" + auditId + " : " + name);
        return new AuditFileDto(id, name, st.contentType(), st.size(), now);
    }

    @Transactional
    public void deleteAuditFile(AppUserPrincipal me, Long fileId) {
        Long etabId = etabOfFile(fileId);
        writable(me, etabId);
        jdbc.update("update etablissement_audit_files set deleted = true where id = ?", fileId); // the file stays on disk (backups)
        audit.log(me.email(), "ETAB_AUDIT_FILE_DELETED", "Etablissement", etabId, "#" + fileId);
    }

    @Transactional
    public Download downloadAuditFile(AppUserPrincipal me, Long fileId) {
        Long etabId = etabOfFile(fileId);
        readable(me, etabId);
        var row = jdbc.query("select original_name, content_type, size_bytes, storage_name from etablissement_audit_files where id = ?",
                (rs, i) -> new Object[]{rs.getString(1), rs.getString(2), rs.getLong(3), rs.getString(4)}, fileId).get(0);
        audit.log(me.email(), "ETAB_AUDIT_FILE_DOWNLOAD", "Etablissement", etabId, (String) row[0]);
        return new Download(storage.resolve((String) row[3]), (String) row[0], (String) row[1], (Long) row[2]);
    }

    private Long etabOfFile(Long fileId) {
        List<Long> r = jdbc.queryForList("select a.etablissement_id from etablissement_audit_files f join etablissement_audits a on a.id = f.audit_id "
                + "where f.id = ? and f.deleted = false and a.deleted = false", Long.class, fileId);
        if (r.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        return r.get(0);
    }

    private static String recommandation(AuditRequest r) {
        String v = r == null || r.recommandation() == null ? "" : r.recommandation().trim();
        if (v.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "AUDIT_EMPTY");
        return v.length() > 8000 ? v.substring(0, 8000) : v;
    }

    private static String cleanName(String n) {
        if (n == null || n.isBlank()) return "document";
        String base = n.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\"<>|:*?]", "_").trim();
        if (base.isEmpty()) return "document";
        return base.length() > 120 ? base.substring(base.length() - 120) : base;
    }

    private Long insert(String sql, Object... args) {
        var kh = new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbc.update(con -> {
            var ps = con.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            return ps;
        }, kh);
        return kh.getKey().longValue();
    }
}
