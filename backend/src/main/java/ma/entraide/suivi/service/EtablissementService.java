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

    public EtablissementService(EtablissementRepository repo, AssociationRepository associations,
                                CategoryRepository categories, BeneficiaryRepository beneficiaries, Scope scope, AuditService audit, CatalogService catalog, org.springframework.jdbc.core.JdbcTemplate jdbc) {
        this.jdbc = jdbc;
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
        AssociationService.requireAdmin(me);
        Association a = associations.findWithProvince(r.associationId()).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "ASSOCIATION_NOT_FOUND"));
        Category c = category(me, r.categoryId());
        String nom = Text.clean(r.nomAr());
        if (repo.existsByAssociationIdAndNomAr(a.getId(), nom)) throw new ApiException(HttpStatus.CONFLICT, "ETABLISSEMENT_EXISTS");
        Etablissement e = new Etablissement();
        fill(e, a, c, nom, r);
        e.setCape(capeFlag(me, c, r.cape(), false));
        details(e, r, false);
        repo.save(e);
        catalog.setLinks(e.getId(), c.getId(), Scope.seesProgrammes(me) ? r.programmeIds() : null, Scope.seesProgrammes(me) ? r.prestationIds() : null, false);
        audit.log(me.email(), "ETABLISSEMENT_CREATED", "Etablissement", e.getId(), nom);
        return dtoWithLinks(me, e, 0);
    }

    @Transactional
    public EtablissementDto update(AppUserPrincipal me, Long id, EtablissementRequest r) {
        AssociationService.requireAdmin(me);
        Etablissement e = find(me, id);
        Association a = associations.findWithProvince(r.associationId()).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "ASSOCIATION_NOT_FOUND"));
        Category c = category(me, r.categoryId());
        String nom = Text.clean(r.nomAr());
        if (repo.existsByAssociationIdAndNomArAndIdNot(a.getId(), nom, id)) throw new ApiException(HttpStatus.CONFLICT, "ETABLISSEMENT_EXISTS");
        boolean wasCape = e.isCape();
        fill(e, a, c, nom, r);
        e.setCape(capeFlag(me, c, r.cape(), wasCape));
        if (e.isCape() != wasCape)   // the stays already recorded follow the new nature of the centre (the suivi stays readable)
            jdbc.update("update beneficiary_assignments set category_code = ? where etablissement_id = ?", e.isCape() ? "cape" : c.getCode(), id);
        details(e, r, true);
        catalog.setLinks(id, c.getId(), Scope.seesProgrammes(me) ? r.programmeIds() : null, Scope.seesProgrammes(me) ? r.prestationIds() : null, true);
        audit.log(me.email(), "ETABLISSEMENT_UPDATED", "Etablissement", id, nom);
        return dtoWithLinks(me, e, beneficiaries.countByEtablissementId(id));
    }

    @Transactional
    public void setActive(AppUserPrincipal me, Long id, boolean actif) {
        AssociationService.requireAdmin(me);
        Etablissement e = find(me, id);
        e.setActif(actif);
        audit.log(me.email(), actif ? "ETABLISSEMENT_UNARCHIVED" : "ETABLISSEMENT_ARCHIVED", "Etablissement", id, e.getNomAr());
    }

    @Transactional
    public void delete(AppUserPrincipal me, Long id) {
        AssociationService.requireAdmin(me);
        Etablissement e = find(me, id);
        long n = beneficiaries.countByEtablissementId(id);
        if (n > 0) throw new ApiException(HttpStatus.CONFLICT, "HAS_BENEFICIARIES", n);
        repo.delete(e);
        audit.log(me.email(), "ETABLISSEMENT_DELETED", "Etablissement", id, e.getNomAr());
    }

    /** An établissement outside the caller's domain is invisible to them. */
    private Etablissement find(AppUserPrincipal me, Long id) {
        Etablissement e = repo.findWithRefs(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
        if (!scope.of(me).sees(e)) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        return e;
    }

    private Category category(AppUserPrincipal me, Long id) {
        Category c = categories.findById(id).filter(Category::isActif).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CATEGORIES"));
        if (!scope.of(me).categoryOk(c.getCode())) throw new ApiException(HttpStatus.FORBIDDEN, "OUT_OF_SCOPE");
        return c;
    }

    /** Names of the persons chosen as "responsable du centre" (only those, not the whole personnel table). */
    private Map<Long, String> responsables() {
        Map<Long, String> m = new HashMap<>();
        jdbc.query("select p.id, p.nom_complet_fr from personnel p join etablissements e on e.responsable_id = p.id", rs -> { m.put(rs.getLong(1), rs.getString(2)); });
        return m;
    }

    /**
     * CAPE centre: always for the CAPE category, always for the CAPE administrator, never for the EPS one;
     * the national ADMIN flags the exceptions (a centre of another category that is a CAPE centre).
     */
    private static boolean capeFlag(AppUserPrincipal me, Category c, Boolean asked, boolean current) {
        if (FicheCape.CODE.equals(c.getCode())) return true;
        return switch (Scope.domain(me.role())) {
            case Scope.CAPE -> true;
            case Scope.EPS -> false;
            default -> asked == null ? current : asked;
        };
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
                e.getTypeLocal(), e.getUtilisation(), e.getLoyer(), e.getLoyerPayeur(), e.getLoyerMontant(), e.getEtatConstruction(), e.getLatitude(), e.getLongitude(), e.isCape());
    }
}
