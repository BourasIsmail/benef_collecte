package ma.entraide.suivi.service;

import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.util.Text;
import ma.entraide.suivi.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Catalogue of programmes (per category) and prestations (per programme), managed by the ADMIN, and the links to the établissements. */
@Service
public class CatalogService {
    public record PrestationDto(Long id, Long programmeId, String nomFr, String nomAr, boolean actif) {}
    public record ProgrammeDto(Long id, Long categoryId, String nomFr, String nomAr, boolean actif, List<PrestationDto> prestations) {}
    public record ProgrammeRequest(Long categoryId, String nomFr, String nomAr, Boolean actif) {}
    public record PrestationRequest(Long programmeId, String nomFr, String nomAr, Boolean actif) {}
    public record Links(Map<Long, List<Long>> programmes, Map<Long, List<Long>> prestations) {}

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public CatalogService(JdbcTemplate jdbc, AuditService audit) { this.jdbc = jdbc; this.audit = audit; }

    @Transactional(readOnly = true)
    public List<ProgrammeDto> list(AppUserPrincipal me, Long categoryId, boolean includeInactive) {
        if (!Scope.seesProgrammes(me) && me.role() != ma.entraide.suivi.domain.Role.ADMIN_CAPE) return List.of();
        Map<Long, List<PrestationDto>> byProg = new HashMap<>();
        jdbc.query("select id, programme_id, nom_fr, nom_ar, actif from prestations" + (includeInactive ? "" : " where actif = true") + " order by nom_fr",
                rs -> { byProg.computeIfAbsent(rs.getLong(2), k -> new ArrayList<>())
                        .add(new PrestationDto(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getBoolean(5))); });
        StringBuilder sql = new StringBuilder("select id, category_id, nom_fr, nom_ar, actif from programmes where 1=1");
        List<Object> args = new ArrayList<>();
        if (categoryId != null) { sql.append(" and category_id = ?"); args.add(categoryId); }
        if (!includeInactive) sql.append(" and actif = true");
        if (Scope.EPS.equals(Scope.domain(me.role()))) sql.append(" and category_id not in (select id from categories where code = 'cape')");
        if (Scope.CAPE.equals(Scope.domain(me.role()))) sql.append(" and category_id in (select id from categories where code = 'cape')");
        sql.append(" order by nom_fr");
        return jdbc.query(sql.toString(), (rs, i) -> new ProgrammeDto(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getBoolean(5),
                byProg.getOrDefault(rs.getLong(1), List.of())), args.toArray());
    }

    @Transactional
    public ProgrammeDto createProgramme(AppUserPrincipal me, ProgrammeRequest r) {
        requireCatalogAdmin(me);
        checkCategory(me, r.categoryId());
        String fr = name(r.nomFr()), ar = name(r.nomAr());
        if (r.categoryId() == null || jdbc.queryForObject("select count(*) from categories where id = ?", Integer.class, r.categoryId()) == 0)
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CATEGORIES");
        if (jdbc.queryForObject("select count(*) from programmes where category_id = ? and nom_fr = ?", Integer.class, r.categoryId(), fr) > 0)
            throw new ApiException(HttpStatus.CONFLICT, "CATALOG_EXISTS");
        Long id = insert("insert into programmes (category_id, nom_fr, nom_ar, actif) values (?,?,?,true)", r.categoryId(), fr, ar);
        audit.log(me.email(), "PROGRAMME_CREATED", "Programme", id, fr);
        return new ProgrammeDto(id, r.categoryId(), fr, ar, true, List.of());
    }

    @Transactional
    public void updateProgramme(AppUserPrincipal me, Long id, ProgrammeRequest r) {
        requireCatalogAdmin(me);
        checkProgramme(me, id);
        String fr = name(r.nomFr()), ar = name(r.nomAr());
        int n = jdbc.update("update programmes set nom_fr = ?, nom_ar = ?, actif = ? where id = ?", fr, ar, r.actif() == null || r.actif(), id);
        if (n == 0) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        audit.log(me.email(), "PROGRAMME_UPDATED", "Programme", id, fr);
    }

    @Transactional
    public void deleteProgramme(AppUserPrincipal me, Long id) {
        requireCatalogAdmin(me);
        checkProgramme(me, id);
        if (jdbc.queryForObject("select count(*) from prestations where programme_id = ?", Integer.class, id) > 0) throw new ApiException(HttpStatus.CONFLICT, "HAS_PRESTATIONS");
        if (jdbc.queryForObject("select count(*) from etablissement_programmes where programme_id = ?", Integer.class, id) > 0) throw new ApiException(HttpStatus.CONFLICT, "CATALOG_IN_USE");
        if (jdbc.update("delete from programmes where id = ?", id) == 0) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        audit.log(me.email(), "PROGRAMME_DELETED", "Programme", id, null);
    }

    @Transactional
    public PrestationDto createPrestation(AppUserPrincipal me, PrestationRequest r) {
        requireCatalogAdmin(me);
        checkProgramme(me, r.programmeId());
        String fr = name(r.nomFr()), ar = name(r.nomAr());
        if (r.programmeId() == null || jdbc.queryForObject("select count(*) from programmes where id = ?", Integer.class, r.programmeId()) == 0)
            throw new ApiException(HttpStatus.BAD_REQUEST, "PROGRAMME_NOT_FOUND");
        if (jdbc.queryForObject("select count(*) from prestations where programme_id = ? and nom_fr = ?", Integer.class, r.programmeId(), fr) > 0)
            throw new ApiException(HttpStatus.CONFLICT, "CATALOG_EXISTS");
        Long id = insert("insert into prestations (programme_id, nom_fr, nom_ar, actif) values (?,?,?,true)", r.programmeId(), fr, ar);
        audit.log(me.email(), "PRESTATION_CREATED", "Prestation", id, fr);
        return new PrestationDto(id, r.programmeId(), fr, ar, true);
    }

    @Transactional
    public void updatePrestation(AppUserPrincipal me, Long id, PrestationRequest r) {
        requireCatalogAdmin(me);
        checkPrestation(me, id);
        String fr = name(r.nomFr()), ar = name(r.nomAr());
        int n = jdbc.update("update prestations set nom_fr = ?, nom_ar = ?, actif = ? where id = ?", fr, ar, r.actif() == null || r.actif(), id);
        if (n == 0) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        audit.log(me.email(), "PRESTATION_UPDATED", "Prestation", id, fr);
    }

    @Transactional
    public void deletePrestation(AppUserPrincipal me, Long id) {
        requireCatalogAdmin(me);
        checkPrestation(me, id);
        if (jdbc.queryForObject("select count(*) from etablissement_prestations where prestation_id = ?", Integer.class, id) > 0) throw new ApiException(HttpStatus.CONFLICT, "CATALOG_IN_USE");
        if (jdbc.update("delete from prestations where id = ?", id) == 0) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        audit.log(me.email(), "PRESTATION_DELETED", "Prestation", id, null);
    }

    // ---- links with the établissements

    /** All links at once (the table is small); the maps are keyed by établissement id. */
    @Transactional(readOnly = true)
    public Links links() {
        Map<Long, List<Long>> p = new HashMap<>(), s = new HashMap<>();
        jdbc.query("select etablissement_id, programme_id from etablissement_programmes order by programme_id", rs -> { p.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>()).add(rs.getLong(2)); });
        jdbc.query("select etablissement_id, prestation_id from etablissement_prestations order by prestation_id", rs -> { s.computeIfAbsent(rs.getLong(1), k -> new ArrayList<>()).add(rs.getLong(2)); });
        return new Links(p, s);
    }

    @Transactional(readOnly = true)
    public Links linksOf(Long etablissementId) {
        Links all = new Links(new HashMap<>(), new HashMap<>());
        jdbc.query("select programme_id from etablissement_programmes where etablissement_id = ? order by programme_id", rs -> { all.programmes().computeIfAbsent(etablissementId, k -> new ArrayList<>()).add(rs.getLong(1)); }, etablissementId);
        jdbc.query("select prestation_id from etablissement_prestations where etablissement_id = ? order by prestation_id", rs -> { all.prestations().computeIfAbsent(etablissementId, k -> new ArrayList<>()).add(rs.getLong(1)); }, etablissementId);
        return all;
    }

    /**
     * Replaces the programmes and prestations of an établissement. Programmes must belong to its category, prestations to a selected
     * programme; an entry that is deactivated can stay if it was already linked. Null lists keep the current ones that are still valid.
     */
    @Transactional
    public void setLinks(Long etabId, Long categoryId, List<Long> programmeIds, List<Long> prestationIds, boolean keepWhenNull) {
        List<Long> curP = jdbc.queryForList("select programme_id from etablissement_programmes where etablissement_id = ?", Long.class, etabId);
        List<Long> curS = jdbc.queryForList("select prestation_id from etablissement_prestations where etablissement_id = ?", Long.class, etabId);
        boolean keep = keepWhenNull && programmeIds == null && prestationIds == null;
        Set<Long> progs = new LinkedHashSet<>(programmeIds == null ? (keep ? curP : List.of()) : programmeIds);
        Set<Long> prests = new LinkedHashSet<>(prestationIds == null ? (keep ? curS : List.of()) : prestationIds);
        Set<Long> okProgs = new HashSet<>();
        for (Long id : progs) {
            List<Boolean> row = jdbc.query("select actif from programmes where id = ? and category_id = ?", (rs, i) -> rs.getBoolean(1), id, categoryId);
            if (row.isEmpty() || (!row.get(0) && !curP.contains(id))) {
                if (keep) continue; // category changed: silently drop what no longer fits
                throw new ApiException(HttpStatus.BAD_REQUEST, "PROGRAMME_INVALID");
            }
            okProgs.add(id);
        }
        Set<Long> okPrests = new HashSet<>();
        for (Long id : prests) {
            List<Object[]> row = jdbc.query("select programme_id, actif from prestations where id = ?", (rs, i) -> new Object[]{rs.getLong(1), rs.getBoolean(2)}, id);
            boolean valid = !row.isEmpty() && okProgs.contains((Long) row.get(0)[0]) && ((Boolean) row.get(0)[1] || curS.contains(id));
            if (!valid) { if (keep) continue; throw new ApiException(HttpStatus.BAD_REQUEST, "PRESTATION_INVALID"); }
            okPrests.add(id);
        }
        jdbc.update("delete from etablissement_prestations where etablissement_id = ?", etabId);
        jdbc.update("delete from etablissement_programmes where etablissement_id = ?", etabId);
        for (Long id : okProgs) jdbc.update("insert into etablissement_programmes (etablissement_id, programme_id) values (?,?)", etabId, id);
        for (Long id : okPrests) jdbc.update("insert into etablissement_prestations (etablissement_id, prestation_id) values (?,?)", etabId, id);
    }

    /** The catalogue is managed by the ADMIN and the EPS administrator (never the CAPE accounts). */
    static void requireCatalogAdmin(AppUserPrincipal me) {
        if (me.role() != ma.entraide.suivi.domain.Role.ADMIN && me.role() != ma.entraide.suivi.domain.Role.ADMIN_EPS && me.role() != ma.entraide.suivi.domain.Role.ADMIN_CAPE)
            throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN_ONLY");
    }

    private boolean isCape(Long categoryId) {
        return categoryId != null && jdbc.queryForObject("select count(*) from categories where id = ? and code = 'cape'", Integer.class, categoryId) > 0;
    }

    private void checkCategory(AppUserPrincipal me, Long categoryId) {
        if ((Scope.EPS.equals(Scope.domain(me.role())) && isCape(categoryId)) || (Scope.CAPE.equals(Scope.domain(me.role())) && !isCape(categoryId))) throw new ApiException(HttpStatus.FORBIDDEN, "OUT_OF_SCOPE");
    }

    private void checkProgramme(AppUserPrincipal me, Long programmeId) {
        List<Long> c = jdbc.queryForList("select category_id from programmes where id = ?", Long.class, programmeId);
        if (c.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        checkCategory(me, c.get(0));
    }

    private void checkPrestation(AppUserPrincipal me, Long prestationId) {
        List<Long> p = jdbc.queryForList("select programme_id from prestations where id = ?", Long.class, prestationId);
        if (p.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        checkProgramme(me, p.get(0));
    }

    private static String name(String s) {
        String v = s == null ? "" : Text.clean(s);
        if (v.isEmpty() || v.length() > 255) throw new ApiException(HttpStatus.BAD_REQUEST, "CATALOG_NAME_INVALID");
        return v;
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
