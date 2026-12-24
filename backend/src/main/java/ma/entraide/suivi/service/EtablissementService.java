package ma.entraide.suivi.service;

import ma.entraide.suivi.domain.Association;
import ma.entraide.suivi.domain.Category;
import ma.entraide.suivi.domain.Etablissement;
import ma.entraide.suivi.repo.*;
import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.util.Text;
import ma.entraide.suivi.web.ApiException;
import ma.entraide.suivi.web.Dtos.EtablissementDto;
import ma.entraide.suivi.web.Dtos.EtablissementRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everybody can read the établissements of their perimeter; only the ADMIN can create, change, archive or delete them. */
@Service
public class EtablissementService {
    private final EtablissementRepository repo;
    private final AssociationRepository associations;
    private final CategoryRepository categories;
    private final BeneficiaryRepository beneficiaries;
    private final Scope scope;
    private final AuditService audit;
    private final CatalogService catalog;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final SettingsService settings;
    private final ProvinceRepository provinces;
    private final ma.entraide.suivi.suivirh.SuiviRhService suiviRh;
    private final ma.entraide.suivi.repo.CommuneRepository communes;

    public EtablissementService(EtablissementRepository repo, AssociationRepository associations,
                                CategoryRepository categories, BeneficiaryRepository beneficiaries, Scope scope, AuditService audit, CatalogService catalog, org.springframework.jdbc.core.JdbcTemplate jdbc, SettingsService settings, ProvinceRepository provinces, ma.entraide.suivi.suivirh.SuiviRhService suiviRh, ma.entraide.suivi.repo.CommuneRepository communes) {
        this.communes = communes; this.suiviRh = suiviRh; this.jdbc = jdbc; this.settings = settings; this.provinces = provinces;
        this.repo = repo; this.associations = associations; this.categories = categories;
        this.beneficiaries = beneficiaries; this.scope = scope; this.audit = audit; this.catalog = catalog;
    }

    @Transactional(readOnly = true)
    public List<EtablissementDto> list(AppUserPrincipal me, Long associationId, Long provinceId, Long categoryId, String q, boolean includeArchived) {
        var v = scope.of(me);
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] r : repo.countActiveBeneficiaries()) counts.put((Long) r[0], (Long) r[1]);
        var links = catalog.links();
        boolean progs = Scope.seesProgrammes(me);
        Map<Long, String> resp = responsables();
        String term = Text.normAr(q);
        return repo.findScoped(v.all(), v.ids(), v.dom()).stream()
                .filter(e -> includeArchived || e.isActif())
                .filter(e -> associationId == null || e.getAssociation().getId().equals(associationId))
                .filter(e -> provinceId == null || e.getProvince().getId().equals(provinceId))
                .filter(e -> categoryId == null || e.getCategory().getId().equals(categoryId))
                .filter(e -> term.isEmpty() || Text.normAr(e.getNomAr()).contains(term) || Text.normAr(e.getAssociation().getNomAr()).contains(term))
                .map(e -> toDto(e, resp.get(e.getResponsableId()), counts.getOrDefault(e.getId(), 0L), progs ? links.programmes().getOrDefault(e.getId(), List.of()) : List.of(), progs ? links.prestations().getOrDefault(e.getId(), List.of()) : List.of())).toList();
    }

    @Transactional
    public EtablissementDto create(AppUserPrincipal me, EtablissementRequest r) {
        guard(me);
        Category c = category(me, r.categoryId());
        Association a = resolveAssociation(me, r, c, null);
        String nom = Text.clean(r.nomAr());
        if (repo.existsByAssociationIdAndNomAr(a.getId(), nom)) throw new ApiException(HttpStatus.CONFLICT, "ETABLISSEMENT_EXISTS");
        Etablissement e = new Etablissement();
        fill(e, a, c, nom, r);
        details(e, r, false);
        repo.save(e);
        catalog.setLinks(e.getId(), c.getId(), Scope.seesProgrammes(me) ? r.programmeIds() : null, Scope.seesProgrammes(me) ? r.prestationIds() : null, false);
        responsableFromSuiviRh(me, e, r);
        audit.log(me.email(), "ETABLISSEMENT_CREATED", "Etablissement", e.getId(), nom);
        return dtoWithLinks(me, e, 0);
    }

    @Transactional
    public EtablissementDto update(AppUserPrincipal me, Long id, EtablissementRequest r) {
        guard(me);
        Etablissement e = find(me, id);
        manageable(me, e);
        Category c = category(me, r.categoryId());
        Association a = resolveAssociation(me, r, c, id);
        String nom = Text.clean(r.nomAr());
        if (repo.existsByAssociationIdAndNomArAndIdNot(a.getId(), nom, id)) throw new ApiException(HttpStatus.CONFLICT, "ETABLISSEMENT_EXISTS");
        fill(e, a, c, nom, r);
        details(e, r, true);
        catalog.setLinks(id, c.getId(), Scope.seesProgrammes(me) ? r.programmeIds() : null, Scope.seesProgrammes(me) ? r.prestationIds() : null, true);
        responsableFromSuiviRh(me, e, r);
        audit.log(me.email(), "ETABLISSEMENT_UPDATED", "Etablissement", id, nom);
        return dtoWithLinks(me, e, beneficiaries.countByEtablissementId(id));
    }

    @Transactional
    public void setActive(AppUserPrincipal me, Long id, boolean actif) {
        guard(me);
        Etablissement e = find(me, id);
        manageable(me, e);
        e.setActif(actif);
        audit.log(me.email(), actif ? "ETABLISSEMENT_UNARCHIVED" : "ETABLISSEMENT_ARCHIVED", "Etablissement", id, e.getNomAr());
    }

    @Transactional
    public void delete(AppUserPrincipal me, Long id) {
        guard(me);
        Etablissement e = find(me, id);
        manageable(me, e);
        long n = beneficiaries.countByEtablissementId(id);
        if (n > 0) throw new ApiException(HttpStatus.CONFLICT, "HAS_BENEFICIARIES", n);
        Integer staff = jdbc.queryForObject("select count(*) from personnel where etablissement_id = ?", Integer.class, id);
        if (staff != null && staff > 0) throw new ApiException(HttpStatus.CONFLICT, "HAS_PERSONNEL", staff);
        Integer data = jdbc.queryForObject("select (select count(*) from etablissement_subventions where etablissement_id = ?) + (select count(*) from etablissement_audits where etablissement_id = ?)", Integer.class, id, id);
        if (data != null && data > 0) throw new ApiException(HttpStatus.CONFLICT, "HAS_ETAB_DATA", data);
        // programme / prestation links go with the centre
        jdbc.update("delete from etablissement_prestations where etablissement_id = ?", id);
        jdbc.update("delete from etablissement_programmes where etablissement_id = ?", id);
        repo.delete(e);
        audit.log(me.email(), "ETABLISSEMENT_DELETED", "Etablissement", id, e.getNomAr());
    }

    /** Writers: administrators, and the CAPE provincial accounts (own province, CAPE category, while the province entry is open). */
    /** Optional: responsible chosen in the SUIVI RH list of the province; imported as personnel of this établissement, then designated. */
    private void responsableFromSuiviRh(AppUserPrincipal me, Etablissement e, EtablissementRequest r) {
        if (r.responsablePpr() == null || r.responsablePpr().isBlank()) return;
        e.setResponsableId(suiviRh.importResponsable(me, e, r.responsableSuiviRhProvinceId(), r.responsablePpr().trim()));
        repo.saveAndFlush(e);
    }

    private void guard(AppUserPrincipal me) {
        if (!Scope.manages(me)) throw new ApiException(HttpStatus.FORBIDDEN, "ADMIN_ONLY");
        if (Scope.isProvince(me) && !settings.provinceEntryOpen()) throw new ApiException(HttpStatus.FORBIDDEN, "ENTRY_FROZEN");
    }

    /**
     * A CAPE-category centre whose programmes include "CAPE" (and not "UPE") has no association of its own: it is held by the technical
     * association "Entraide Nationale" of its province (the province is then given by the request). Otherwise the association is required.
     */
    private Association resolveAssociation(AppUserPrincipal me, EtablissementRequest r, Category c, Long etabId) {
        if (FicheCape.CODE.equals(c.getCode()) && withoutAssociation(r, etabId)) {
            var v = scope.of(me);
            Long pid = r.provinceId() != null ? r.provinceId() : (!v.all() && v.ids().size() == 1 ? v.ids().get(0) : null);
            if (pid == null) throw invalid("provinceId");
            var p = provinces.findById(pid).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "PROVINCE_NOT_FOUND"));
            if (!v.contains(p.getId())) throw new ApiException(HttpStatus.FORBIDDEN, "OUT_OF_SCOPE");
            return associations.findByProvinceIdAndSystemeTrue(p.getId()).orElseGet(() -> {
                Association a = new Association();
                a.setProvince(p); a.setNomAr(SYSTEM_ASSOCIATION); a.setSysteme(true);
                return associations.save(a);
            });
        }
        if (r.associationId() == null) throw new ApiException(HttpStatus.BAD_REQUEST, "ASSOCIATION_NOT_FOUND");
        Association a = associations.findWithProvince(r.associationId()).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "ASSOCIATION_NOT_FOUND"));
        if (a.isSysteme()) throw new ApiException(HttpStatus.BAD_REQUEST, "ASSOCIATION_NOT_FOUND");
        inScope(me, a);
        return a;
    }

    private static final String SYSTEM_ASSOCIATION = "التعاون الوطني";

    private boolean withoutAssociation(EtablissementRequest r, Long etabId) {
        List<Long> ids = r.programmeIds() != null ? r.programmeIds()
                : (etabId == null ? List.of() : jdbc.queryForList("select programme_id from etablissement_programmes where etablissement_id = ?", Long.class, etabId));
        if (ids.isEmpty()) return false;
        List<String> names = jdbc.queryForList("select nom_fr from programmes where id in (" + String.join(",", java.util.Collections.nCopies(ids.size(), "?")) + ")", String.class, ids.toArray());
        boolean cape = names.stream().anyMatch(n -> "CAPE".equalsIgnoreCase(n.trim()));
        boolean upe = names.stream().anyMatch(n -> "UPE".equalsIgnoreCase(n.trim()));
        return cape && !upe;
    }

    private void inScope(AppUserPrincipal me, Association a) {
        if (!scope.of(me).contains(a.getProvince().getId())) throw new ApiException(HttpStatus.FORBIDDEN, "OUT_OF_SCOPE");
    }

    /** An établissement outside the caller's domain is invisible to them. */
    private Etablissement find(AppUserPrincipal me, Long id) {
        Etablissement e = repo.findWithRefs(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
        if (!scope.of(me).sees(e)) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        return e;
    }

    /** The combined CAPE+EPS accounts manage the CAPE centres only. */
    private void manageable(AppUserPrincipal me, Etablissement e) {
        if (Scope.capeEps(me) && (e.getCategory() == null || !FicheCape.CODE.equals(e.getCategory().getCode()))) throw new ApiException(HttpStatus.FORBIDDEN, "OUT_OF_SCOPE");
    }

    private Category category(AppUserPrincipal me, Long id) {
        Category c = categories.findById(id).filter(Category::isActif).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CATEGORIES"));
        if (!scope.of(me).domainOk(c.getCode()) || (Scope.capeEps(me) && !FicheCape.CODE.equals(c.getCode()))) throw new ApiException(HttpStatus.FORBIDDEN, "OUT_OF_SCOPE");
        return c;
    }

    /** Names of the persons chosen as "responsable du centre" (only those, not the whole personnel table). */
    private Map<Long, String> responsables() {
        Map<Long, String> m = new HashMap<>();
        jdbc.query("select p.id, p.nom_complet_fr from personnel p join etablissements e on e.responsable_id = p.id", rs -> { m.put(rs.getLong(1), rs.getString(2)); });
        return m;
    }

    private static ApiException invalid(String field) { return new ApiException(HttpStatus.BAD_REQUEST, "ETAB_INVALID", Map.of("field", field)); }

    private static String req(String s, String field) {
        String v = s == null ? "" : Text.clean(s);
        if (v.isEmpty() || v.length() > 255) throw invalid(field);
        return v;
    }

    private static String oneOf(String v, java.util.Set<String> allowed, String field) {
        if (v == null || !allowed.contains(v)) throw invalid(field);
        return v;
    }

    private static final java.util.regex.Pattern PHONE = java.util.regex.Pattern.compile("^[0-9+ ]{8,20}$");

    private static String phone(String s, String field) {
        if (s == null || s.isBlank()) return null;
        if (!PHONE.matcher(s.trim()).matches()) throw invalid(field);
        return s.trim();
    }

    /** Identification, local, rent and location: required together (rent details only when there is a rent). */
    private void details(Etablissement e, EtablissementRequest r, boolean existing) {
        e.setNomFr(req(r.nomFr(), "nomFr"));
        e.setAdresse(req(r.adresse(), "adresse"));
        String code = blank(r.code());
        if (code != null && code.length() > 40) throw invalid("code");
        e.setCode(code);
        e.setTelephone(phone(r.telephone(), "telephone"));
        e.setFax(phone(r.fax(), "fax"));
        e.setMilieu(oneOf(r.milieu(), java.util.Set.of("URBAIN", "RURAL"), "milieu"));
        // required: a commune of the province of the association
        if (r.communeId() == null) throw invalid("communeId");
        var communeRows = jdbc.queryForList("select min_lng, max_lng, min_lat, max_lat, shape from communes where id = ? and province_id = ?", r.communeId(), e.getAssociation().getProvince().getId());
        if (communeRows.isEmpty()) throw invalid("communeId");
        var box = communeRows.get(0);
        e.setCommune(communes.getReferenceById(r.communeId()));
        e.setTypeLocal(oneOf(r.typeLocal(), java.util.Set.of("CENTRE_SOCIAL", "DEPOT"), "typeLocal"));
        e.setUtilisation(oneOf(r.utilisation(), java.util.Set.of("UTILISE", "NON_UTILISE", "PARTIELLEMENT"), "utilisation"));
        e.setEtatConstruction(oneOf(r.etatConstruction(), java.util.Set.of("BON", "MOYEN", "MAUVAIS"), "etatConstruction"));
        if (r.loyer() == null) throw invalid("loyer");
        e.setLoyer(r.loyer());
        if (r.loyer()) {
            e.setLoyerPayeur(req(r.loyerPayeur(), "loyerPayeur"));
            if (r.loyerMontant() == null || r.loyerMontant().signum() < 0 || r.loyerMontant().compareTo(new java.math.BigDecimal("10000000")) > 0) throw invalid("loyerMontant");
            e.setLoyerMontant(r.loyerMontant());
        } else { e.setLoyerPayeur(null); e.setLoyerMontant(null); }
        if (r.latitude() == null || r.latitude().doubleValue() < 20 || r.latitude().doubleValue() > 36.5) throw invalid("latitude");
        if (r.longitude() == null || r.longitude().doubleValue() < -17.5 || r.longitude().doubleValue() > -0.5) throw invalid("longitude");
        // exception: asks the detailed fiche although outside the 3 categories (meaningless for CAPE, which has its own fiche)
        // the position must stay inside the commune (real outline, 30 m tolerance; bounding box if no outline); a few communes have neither and are not checked
        if (box.get("shape") != null) {
            if (!CommuneGeo.contains((String) box.get("shape"), r.latitude().doubleValue(), r.longitude().doubleValue(), 30)) throw new ApiException(HttpStatus.BAD_REQUEST, "COORD_OUTSIDE_COMMUNE");
        } else if (box.get("min_lat") != null) {
            double tol = 0.0005, la = r.latitude().doubleValue(), ln = r.longitude().doubleValue();
            if (la < ((Number) box.get("min_lat")).doubleValue() - tol || la > ((Number) box.get("max_lat")).doubleValue() + tol
                    || ln < ((Number) box.get("min_lng")).doubleValue() - tol || ln > ((Number) box.get("max_lng")).doubleValue() + tol)
                throw new ApiException(HttpStatus.BAD_REQUEST, "COORD_OUTSIDE_COMMUNE");
        }
        e.setFicheDetaillee(Boolean.TRUE.equals(r.ficheDetaillee()) && !FicheCodec.appliesCape(e) && !(e.getCategory() != null && Fiche.CATEGORIES.contains(e.getCategory().getCode())));
        e.setLatitude(r.latitude().setScale(6, java.math.RoundingMode.HALF_UP));
        e.setLongitude(r.longitude().setScale(6, java.math.RoundingMode.HALF_UP));
        // the person in charge must be part of this établissement's personnel
        if (r.responsableId() != null) {
            if (!existing || jdbc.queryForObject("select count(*) from personnel where id = ? and etablissement_id = ?", Integer.class, r.responsableId(), e.getId()) == 0)
                throw invalid("responsableId");
        }
        e.setResponsableId(r.responsableId());
    }

    private static void fill(Etablissement e, Association a, Category c, String nom, EtablissementRequest r) {
        e.setAssociation(a);
        e.setCategory(c);
        e.setNomAr(nom);
        e.setTypeEtablissement(blank(r.typeEtablissement()));
        e.setNumeroLicence(blank(r.numeroLicence()));
    }

    private static String blank(String s) { return s == null || s.isBlank() ? null : Text.clean(s); }

    private EtablissementDto dtoWithLinks(AppUserPrincipal me, Etablissement e, long count) {
        if (!Scope.seesProgrammes(me)) return toDto(e, responsables().get(e.getResponsableId()), count, List.of(), List.of());
        var l = catalog.linksOf(e.getId());
        return toDto(e, responsables().get(e.getResponsableId()), count, l.programmes().getOrDefault(e.getId(), List.of()), l.prestations().getOrDefault(e.getId(), List.of()));
    }

    static EtablissementDto toDto(Etablissement e, String responsableNom, long beneficiaryCount, List<Long> programmeIds, List<Long> prestationIds) {
        return new EtablissementDto(e.getId(), e.getAssociation().getId(), e.getAssociation().getNomAr(), e.getProvince().getId(),
                e.getProvince().getNomFr(), e.getProvince().getNomAr(), e.getCategory().getId(), e.getNomAr(),
                e.getTypeEtablissement(), e.getNumeroLicence(), e.isActif(), beneficiaryCount, programmeIds, prestationIds,
                e.getNomFr(), e.getCode(), e.getTelephone(), e.getFax(), e.getAdresse(), e.getResponsableId(), responsableNom, e.getMilieu(),
                e.getTypeLocal(), e.getUtilisation(), e.getLoyer(), e.getLoyerPayeur(), e.getLoyerMontant(), e.getEtatConstruction(), e.getLatitude(), e.getLongitude(), e.isFicheDetaillee(), e.getAssociation().isSysteme(),
                e.getCommune() == null ? null : e.getCommune().getId(), e.getCommune() == null ? null : e.getCommune().getNomAr());
    }
}
