package ma.entraide.suivi.service;

import ma.entraide.suivi.domain.Etablissement;
import ma.entraide.suivi.repo.EtablissementRepository;
import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.util.Text;
import ma.entraide.suivi.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Personnel of the établissements: agents of the Entraide Nationale (imported from SUIVI RH, identity read-only) and
 * external staff (entered here). Same perimeter rules as the beneficiaries (province + EPS/CAPE domain, entry freeze, regions read-only).
 */
@Service
public class PersonnelService {
    public static final String ENTRAIDE = "ENTRAIDE", EXTERNE = "EXTERNE";
    public static final Set<String> TYPES = Set.of("DIRECTEUR", "EDUCATEUR", "ASSISTANT_SOCIAL", "ENSEIGNANT", "ANIMATEUR", "PSYCHOLOGUE",
            "MEDECIN_INFIRMIER", "AGENT_ADMINISTRATIF", "AGENT_SERVICE", "AUTRE");
    static final Set<String> STATUTS = Set.of("ASSOCIATION", "AUTRE_SECTEUR", "PROMOTION_NATIONALE", "VOLONTAIRE_ETRANGER");
    static final Set<String> SITUATIONS = Set.of("CELIBATAIRE", "MARIE", "DIVORCE", "VEUF");
    static final Set<String> NIVEAUX = Set.of("AUCUN", "PRIMAIRE", "COLLEGE", "LYCEE", "BAC", "BAC2", "BAC3", "BAC5", "DOCTORAT");
    static final Set<String> DIPLOMES = Set.of("AUCUN", "CERTIFICAT", "TECHNICIEN", "TECHNICIEN_SUPERIEUR", "LICENCE", "MASTER", "INGENIEUR", "DOCTORAT", "AUTRE");
    private static final Pattern CIN = Pattern.compile("^[A-Z]{1,2}[0-9]{4,8}$");
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^[0-9+ ]{8,20}$");

    public record PersonnelDto(Long id, String categorie, String typePersonnel, String nomCompletFr, String nomCompletAr, String nom, String prenom,
                               String cin, String sexe, LocalDate dateNaissance, String lieuNaissance, String situationFamiliale, Integer nombreEnfants,
                               String email, String telephone, String niveauScolaire, String diplome, String ppr, String matricule,
                               String gradeAr, String gradeFr, String echelle, Long etablissementId, String etablissementNom, String associationNom,
                               Long provinceId, String provinceNomFr, String provinceNomAr, Long programmeId, String programmeNomFr, String programmeNomAr,
                               Long prestationId, String prestationNomFr, String prestationNomAr, LocalDate dateAffectation,
                               String statutAdministratif, String statutSecteur, String statutOrganisme) {}

    public record PersonnelRequest(Long etablissementId, String typePersonnel, String nom, String prenom, String cin, String sexe, LocalDate dateNaissance,
                                   String lieuNaissance, String situationFamiliale, Integer nombreEnfants, String email, String telephone,
                                   String niveauScolaire, String diplome, Long programmeId, Long prestationId, LocalDate dateAffectation,
                                   String statutAdministratif, String statutSecteur, String statutOrganisme) {}

    private static final String SELECT = "select pe.*, e.nom_ar etab_nom, a.nom_ar asso_nom, p.id prov_id, p.nom_fr prov_fr, p.nom_ar prov_ar, "
            + "pg.nom_fr pg_fr, pg.nom_ar pg_ar, pt.nom_fr pt_fr, pt.nom_ar pt_ar "
            + "from personnel pe join etablissements e on e.id = pe.etablissement_id join associations a on a.id = e.association_id "
            + "join provinces p on p.id = a.province_id join categories c on c.id = e.category_id "
            + "left join programmes pg on pg.id = pe.programme_id left join prestations pt on pt.id = pe.prestation_id where ";

    private final JdbcTemplate jdbc;
    private final EtablissementRepository etablissements;
    private final Scope scope;
    private final SettingsService settings;
    private final AuditService audit;

    public PersonnelService(JdbcTemplate jdbc, EtablissementRepository etablissements, Scope scope, SettingsService settings, AuditService audit) {
        this.jdbc = jdbc; this.etablissements = etablissements; this.scope = scope; this.settings = settings; this.audit = audit;
    }

    // ---- read

    @Transactional(readOnly = true)
    public List<PersonnelDto> list(AppUserPrincipal me, String q, Long etabId, Long provinceId, String categorie, String type) {
        var w = scopeWhere(me);
        StringBuilder sql = new StringBuilder(SELECT).append(w.sql);
        List<Object> args = new ArrayList<>(w.args);
        if (etabId != null) { sql.append(" and pe.etablissement_id = ?"); args.add(etabId); }
        if (provinceId != null) { sql.append(" and p.id = ?"); args.add(provinceId); }
        if (categorie != null && !categorie.isBlank()) { sql.append(" and pe.categorie = ?"); args.add(categorie); }
        if (type != null && !type.isBlank()) { sql.append(" and pe.type_personnel = ?"); args.add(type); }
        sql.append(" order by p.nom_fr, e.nom_ar, pe.nom_complet_fr");
        boolean progs = Scope.seesProgrammes(me);
        String term = Text.normAr(q);
        return jdbc.query(sql.toString(), (rs, i) -> map(rs, progs), args.toArray()).stream()
                .filter(d -> term.isEmpty() || contains(d.nomCompletFr(), term) || contains(d.nomCompletAr(), term) || contains(d.cin(), term)
                        || contains(d.matricule(), term) || contains(d.etablissementNom(), term))
                .toList();
    }

    private static boolean contains(String s, String term) { return s != null && Text.normAr(s).contains(term); }

    @Transactional(readOnly = true)
    public PersonnelDto get(AppUserPrincipal me, Long id) {
        var w = scopeWhere(me);
        List<Object> args = new ArrayList<>(w.args);
        args.add(id);
        var r = jdbc.query(SELECT + w.sql + " and pe.id = ?", (rs, i) -> map(rs, Scope.seesProgrammes(me)), args.toArray());
        if (r.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        return r.get(0);
    }

    private record Where(String sql, List<Object> args) {}

    private Where scopeWhere(AppUserPrincipal me) {
        var v = scope.of(me);
        StringBuilder sb = new StringBuilder();
        List<Object> args = new ArrayList<>();
        if (v.all()) sb.append("1=1");
        else {
            sb.append("p.id in (").append(String.join(",", Collections.nCopies(v.ids().size(), "?"))).append(")");
            args.addAll(v.ids());
        }
        if (Scope.CAPE.equals(v.dom())) sb.append(" and c.code = 'cape'");
        else if (Scope.EPS.equals(v.dom())) sb.append(" and c.code <> 'cape'");
        return new Where(sb.toString(), args);
    }

    private static PersonnelDto map(java.sql.ResultSet rs, boolean progs) throws java.sql.SQLException {
        return new PersonnelDto(rs.getLong("id"), rs.getString("categorie"), rs.getString("type_personnel"), rs.getString("nom_complet_fr"),
                rs.getString("nom_complet_ar"), rs.getString("nom"), rs.getString("prenom"), rs.getString("cin"), rs.getString("sexe"),
                rs.getObject("date_naissance", LocalDate.class), rs.getString("lieu_naissance"), rs.getString("situation_familiale"),
                (Integer) rs.getObject("nombre_enfants"), rs.getString("email"), rs.getString("telephone"), rs.getString("niveau_scolaire"),
                rs.getString("diplome"), rs.getString("ppr"), rs.getString("matricule"), rs.getString("grade_ar"), rs.getString("grade_fr"),
                rs.getString("echelle"), rs.getLong("etablissement_id"), rs.getString("etab_nom"), rs.getString("asso_nom"), rs.getLong("prov_id"),
                rs.getString("prov_fr"), rs.getString("prov_ar"),
                progs ? (Long) rs.getObject("programme_id") : null, progs ? rs.getString("pg_fr") : null, progs ? rs.getString("pg_ar") : null,
                progs ? (Long) rs.getObject("prestation_id") : null, progs ? rs.getString("pt_fr") : null, progs ? rs.getString("pt_ar") : null,
                rs.getObject("date_affectation", LocalDate.class),
                rs.getString("statut_administratif"), rs.getString("statut_secteur"), rs.getString("statut_organisme"));
    }

    // ---- write

    /** The établissement must be active, in the caller's perimeter, and the caller allowed to write (entry not frozen for provinces). */
    public Etablissement writableEtab(AppUserPrincipal me, Long etabId) {
        if (!Scope.canWrite(me)) throw new ApiException(HttpStatus.FORBIDDEN, "READ_ONLY");
        if (Scope.isProvince(me) && !settings.provinceEntryOpen()) throw new ApiException(HttpStatus.FORBIDDEN, "ENTRY_FROZEN");
        if (etabId == null) throw new ApiException(HttpStatus.BAD_REQUEST, "ETABLISSEMENT_NOT_FOUND");
        Etablissement e = etablissements.findWithRefs(etabId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ETABLISSEMENT_NOT_FOUND"));
        if (!scope.of(me).sees(e)) throw new ApiException(HttpStatus.FORBIDDEN, "OUT_OF_SCOPE");
        if (!e.isActif()) throw new ApiException(HttpStatus.CONFLICT, "ETABLISSEMENT_ARCHIVED");
        return e;
    }

    @Transactional
    public PersonnelDto create(AppUserPrincipal me, PersonnelRequest r) {
        Etablissement e = writableEtab(me, r.etablissementId());
        String type = requireType(r.typePersonnel());
        String nom = required(r.nom()), prenom = required(r.prenom());
        String cin = normCin(r.cin());
        if (cin == null) throw invalid("cin");
        if (r.sexe() == null || !(r.sexe().equals("M") || r.sexe().equals("F"))) throw invalid("sexe");
        if (r.dateNaissance() == null) throw invalid("dateNaissance");
        String lieu = required(r.lieuNaissance());
        String email = required(r.email());
        validate(r, cin, email);
        if (jdbc.queryForObject("select count(*) from personnel where cin = ?", Integer.class, cin) > 0) throw new ApiException(HttpStatus.CONFLICT, "PERSONNEL_CIN_EXISTS");
        Long[] pp = programme(me, e, r.programmeId(), r.prestationId(), null, null);
        Long id = insert("insert into personnel (categorie, type_personnel, nom_complet_fr, nom, prenom, cin, sexe, date_naissance, lieu_naissance, situation_familiale, nombre_enfants, "
                        + "email, telephone, niveau_scolaire, diplome, etablissement_id, programme_id, prestation_id, date_affectation, statut_administratif, statut_secteur, statut_organisme, created_by) values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                EXTERNE, type, nom.toUpperCase() + " " + prenom, nom.toUpperCase(), prenom, cin, r.sexe(), r.dateNaissance(), lieu, blank(r.situationFamiliale()), r.nombreEnfants(),
                email, blank(r.telephone()), blank(r.niveauScolaire()), blank(r.diplome()), e.getId(), pp[0], pp[1], r.dateAffectation() == null ? LocalDate.now() : r.dateAffectation(),
                r.statutAdministratif(), statutSecteur(r), statutOrganisme(r), me.email());
        audit.log(me.email(), "PERSONNEL_CREATED", "Personnel", id, nom + " " + prenom);
        return get(me, id);
    }

    @Transactional
    public PersonnelDto update(AppUserPrincipal me, Long id, PersonnelRequest r) {
        PersonnelDto cur = get(me, id);
        Etablissement e = writableEtab(me, r.etablissementId() == null ? cur.etablissementId() : r.etablissementId());
        // moving to another établissement of another province: administrators only (same rule as beneficiaries)
        if (!Objects.equals(e.getProvince().getId(), cur.provinceId()) && !Scope.isAdmin(me)) throw new ApiException(HttpStatus.FORBIDDEN, "TRANSFER_ADMIN_ONLY");
        String type = requireType(r.typePersonnel() == null ? cur.typePersonnel() : r.typePersonnel());
        Long[] pp = Scope.seesProgrammes(me)
                ? programme(me, e, r.programmeId(), r.prestationId(), cur.programmeId(), cur.prestationId())
                : (Objects.equals(e.getId(), cur.etablissementId()) ? new Long[]{cur.programmeId(), cur.prestationId()} : new Long[]{null, null});
        LocalDate date = r.dateAffectation() == null ? cur.dateAffectation() : r.dateAffectation();
        if (ENTRAIDE.equals(cur.categorie())) {
            jdbc.update("update personnel set type_personnel=?, etablissement_id=?, programme_id=?, prestation_id=?, date_affectation=?, updated_at=now(3), updated_by=? where id=?",
                    type, e.getId(), pp[0], pp[1], date, me.email(), id);
        } else {
            String nom = required(r.nom()), prenom = required(r.prenom());
            String cin = normCin(r.cin());
            if (cin == null) throw invalid("cin");
            if (r.sexe() == null || !(r.sexe().equals("M") || r.sexe().equals("F"))) throw invalid("sexe");
            if (r.dateNaissance() == null) throw invalid("dateNaissance");
            String lieu = required(r.lieuNaissance()), email = required(r.email());
            validate(r, cin, email);
            if (jdbc.queryForObject("select count(*) from personnel where cin = ? and id <> ?", Integer.class, cin, id) > 0) throw new ApiException(HttpStatus.CONFLICT, "PERSONNEL_CIN_EXISTS");
            jdbc.update("update personnel set type_personnel=?, nom_complet_fr=?, nom=?, prenom=?, cin=?, sexe=?, date_naissance=?, lieu_naissance=?, situation_familiale=?, nombre_enfants=?, "
                            + "email=?, telephone=?, niveau_scolaire=?, diplome=?, etablissement_id=?, programme_id=?, prestation_id=?, date_affectation=?, statut_administratif=?, statut_secteur=?, statut_organisme=?, updated_at=now(3), updated_by=? where id=?",
                    type, nom.toUpperCase() + " " + prenom, nom.toUpperCase(), prenom, cin, r.sexe(), r.dateNaissance(), lieu, blank(r.situationFamiliale()), r.nombreEnfants(),
                    email, blank(r.telephone()), blank(r.niveauScolaire()), blank(r.diplome()), e.getId(), pp[0], pp[1], date, r.statutAdministratif(), statutSecteur(r), statutOrganisme(r), me.email(), id);
        }
        // a person who leaves an établissement is no longer its "responsable"
        jdbc.update("update etablissements set responsable_id = null where responsable_id = ? and id <> ?", id, e.getId());
        audit.log(me.email(), "PERSONNEL_UPDATED", "Personnel", id, cur.nomCompletFr());
        return get(me, id);
    }

    @Transactional
    public void delete(AppUserPrincipal me, Long id) {
        PersonnelDto cur = get(me, id);
        writableEtab(me, cur.etablissementId());
        jdbc.update("delete from personnel where id = ?", id);
        audit.log(me.email(), "PERSONNEL_DELETED", "Personnel", id, cur.nomCompletFr());
    }

    /** Inserts an agent read from SUIVI RH (identity comes from the server-side read, never from the browser). */
    public Long insertImported(AppUserPrincipal me, Etablissement e, String type, String ppr, String matricule, String nameFr, String nameAr,
                               String gradeAr, String gradeFr, String echelle, Long programmeId, Long prestationId, LocalDate date) {
        Long id = insert("insert into personnel (categorie, type_personnel, nom_complet_fr, nom_complet_ar, ppr, matricule, grade_ar, grade_fr, echelle, etablissement_id, programme_id, prestation_id, date_affectation, created_by) "
                        + "values (?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                ENTRAIDE, type, nameFr != null ? nameFr : (nameAr != null ? nameAr : ppr), nameAr, ppr, matricule, gradeAr, gradeFr, echelle, e.getId(), programmeId, prestationId,
                date == null ? LocalDate.now() : date, me.email());
        audit.log(me.email(), "PERSONNEL_IMPORTED", "Personnel", id, ppr);
        return id;
    }

    /** {id, etablissement_id} of the person already imported with this PPR, or null. */
    public Long[] findByPpr(String ppr) {
        var l = jdbc.query("select id, etablissement_id from personnel where ppr = ?", (rs, i) -> new Long[]{rs.getLong(1), rs.getLong(2)}, ppr);
        return l.isEmpty() ? null : l.get(0);
    }

    public Set<String> importedPprs() {
        return new HashSet<>(jdbc.queryForList("select ppr from personnel where ppr is not null", String.class));
    }

    /** Programme / prestation must be those of the établissement; prestation belongs to the programme. Null = none. */
    public Long[] programme(AppUserPrincipal me, Etablissement e, Long programmeId, Long prestationId, Long keepProg, Long keepPrest) {
        if (!Scope.seesProgrammes(me)) return new Long[]{null, null};
        if (programmeId == null) {
            if (prestationId != null) throw new ApiException(HttpStatus.BAD_REQUEST, "PRESTATION_INVALID");
            return new Long[]{null, null};
        }
        if (jdbc.queryForObject("select count(*) from etablissement_programmes where etablissement_id = ? and programme_id = ?", Integer.class, e.getId(), programmeId) == 0)
            throw new ApiException(HttpStatus.BAD_REQUEST, "PROGRAMME_INVALID");
        if (prestationId != null && jdbc.queryForObject("select count(*) from etablissement_prestations ep join prestations p on p.id = ep.prestation_id "
                + "where ep.etablissement_id = ? and ep.prestation_id = ? and p.programme_id = ?", Integer.class, e.getId(), prestationId, programmeId) == 0)
            throw new ApiException(HttpStatus.BAD_REQUEST, "PRESTATION_INVALID");
        return new Long[]{programmeId, prestationId};
    }

    // ---- validation helpers

    public static String requireType(String t) {
        if (t == null || !TYPES.contains(t)) throw invalid("typePersonnel");
        return t;
    }

    private static void validate(PersonnelRequest r, String cin, String email) {
        if (!CIN.matcher(cin).matches()) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CIN");
        if (!EMAIL.matcher(email).matches() || email.length() > 190) throw invalid("email");
        if (r.dateNaissance().isAfter(LocalDate.now().minusYears(16)) || r.dateNaissance().isBefore(LocalDate.of(1930, 1, 1))) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_BIRTH_DATE");
        if (r.nombreEnfants() != null && (r.nombreEnfants() < 0 || r.nombreEnfants() > 30)) throw invalid("nombreEnfants");
        if (blank(r.telephone()) != null && !PHONE.matcher(r.telephone().trim()).matches()) throw invalid("telephone");
        if (blank(r.situationFamiliale()) != null && !SITUATIONS.contains(r.situationFamiliale())) throw invalid("situationFamiliale");
        if (blank(r.niveauScolaire()) != null && !NIVEAUX.contains(r.niveauScolaire())) throw invalid("niveauScolaire");
        if (blank(r.diplome()) != null && !DIPLOMES.contains(r.diplome())) throw invalid("diplome");
        if (r.statutAdministratif() == null || !STATUTS.contains(r.statutAdministratif())) throw invalid("statutAdministratif");
        if ("AUTRE_SECTEUR".equals(r.statutAdministratif()) && statutSecteur(r) == null) throw invalid("statutSecteur");
        if ("VOLONTAIRE_ETRANGER".equals(r.statutAdministratif()) && statutOrganisme(r) == null) throw invalid("statutOrganisme");
    }

    /** « Secteur » is only kept for "autre secteur", « organisme » only for a foreign volunteer. */
    private static String statutSecteur(PersonnelRequest r) {
        String v = "AUTRE_SECTEUR".equals(r.statutAdministratif()) && r.statutSecteur() != null ? Text.clean(r.statutSecteur()) : "";
        return v.isEmpty() ? null : v.length() > 190 ? v.substring(0, 190) : v;
    }
    private static String statutOrganisme(PersonnelRequest r) {
        String v = "VOLONTAIRE_ETRANGER".equals(r.statutAdministratif()) && r.statutOrganisme() != null ? Text.clean(r.statutOrganisme()) : "";
        return v.isEmpty() ? null : v.length() > 190 ? v.substring(0, 190) : v;
    }

    private static ApiException invalid(String field) { return new ApiException(HttpStatus.BAD_REQUEST, "PERSONNEL_INVALID", Map.of("field", field)); }

    private static String required(String s) {
        String v = s == null ? "" : Text.clean(s);
        if (v.isEmpty() || v.length() > 190) throw invalid("name");
        return v;
    }

    private static String blank(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    private static String normCin(String cin) {
        if (cin == null || cin.isBlank()) return null;
        return cin.trim().toUpperCase().replaceAll("\\s+", "");
    }

    private Long insert(String sql, Object... args) {
        var kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            var ps = con.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            return ps;
        }, kh);
        return kh.getKey().longValue();
    }
}
