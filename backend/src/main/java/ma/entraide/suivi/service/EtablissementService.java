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

    public EtablissementService(EtablissementRepository repo, AssociationRepository associations,
                                CategoryRepository categories, BeneficiaryRepository beneficiaries, Scope scope, AuditService audit, CatalogService catalog) {
        this.repo = repo; this.associations = associations; this.categories = categories;
        this.beneficiaries = beneficiaries; this.scope = scope; this.audit = audit; this.catalog = catalog;
    }

    @Transactional(readOnly = true)
    public List<EtablissementDto> list(AppUserPrincipal me, Long associationId, Long provinceId, Long categoryId, String q, boolean includeArchived) {
        var v = scope.of(me);
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] r : repo.countActiveBeneficiaries()) counts.put((Long) r[0], (Long) r[1]);
        var links = catalog.links();
        String term = Text.normAr(q);
        return repo.findScoped(v.all(), v.ids()).stream()
                .filter(e -> includeArchived || e.isActif())
                .filter(e -> associationId == null || e.getAssociation().getId().equals(associationId))
                .filter(e -> provinceId == null || e.getProvince().getId().equals(provinceId))
                .filter(e -> categoryId == null || e.getCategory().getId().equals(categoryId))
                .filter(e -> term.isEmpty() || Text.normAr(e.getNomAr()).contains(term) || Text.normAr(e.getAssociation().getNomAr()).contains(term))
                .map(e -> toDto(e, counts.getOrDefault(e.getId(), 0L), links.programmes().getOrDefault(e.getId(), List.of()), links.prestations().getOrDefault(e.getId(), List.of()))).toList();
    }

    @Transactional
    public EtablissementDto create(AppUserPrincipal me, EtablissementRequest r) {
        AssociationService.requireAdmin(me);
        Association a = associations.findWithProvince(r.associationId()).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "ASSOCIATION_NOT_FOUND"));
        Category c = category(r.categoryId());
        String nom = Text.clean(r.nomAr());
        if (repo.existsByAssociationIdAndNomAr(a.getId(), nom)) throw new ApiException(HttpStatus.CONFLICT, "ETABLISSEMENT_EXISTS");
        Etablissement e = new Etablissement();
        fill(e, a, c, nom, r);
        repo.save(e);
        catalog.setLinks(e.getId(), c.getId(), r.programmeIds(), r.prestationIds(), false);
        audit.log(me.email(), "ETABLISSEMENT_CREATED", "Etablissement", e.getId(), nom);
        return dtoWithLinks(e, 0);
    }

    @Transactional
    public EtablissementDto update(AppUserPrincipal me, Long id, EtablissementRequest r) {
        AssociationService.requireAdmin(me);
        Etablissement e = find(id);
        Association a = associations.findWithProvince(r.associationId()).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "ASSOCIATION_NOT_FOUND"));
        Category c = category(r.categoryId());
        String nom = Text.clean(r.nomAr());
        if (repo.existsByAssociationIdAndNomArAndIdNot(a.getId(), nom, id)) throw new ApiException(HttpStatus.CONFLICT, "ETABLISSEMENT_EXISTS");
        fill(e, a, c, nom, r);
        catalog.setLinks(id, c.getId(), r.programmeIds(), r.prestationIds(), true);
        audit.log(me.email(), "ETABLISSEMENT_UPDATED", "Etablissement", id, nom);
        return dtoWithLinks(e, beneficiaries.countByEtablissementId(id));
    }

    @Transactional
    public void setActive(AppUserPrincipal me, Long id, boolean actif) {
        AssociationService.requireAdmin(me);
        Etablissement e = find(id);
        e.setActif(actif);
        audit.log(me.email(), actif ? "ETABLISSEMENT_UNARCHIVED" : "ETABLISSEMENT_ARCHIVED", "Etablissement", id, e.getNomAr());
    }

    @Transactional
    public void delete(AppUserPrincipal me, Long id) {
        AssociationService.requireAdmin(me);
        Etablissement e = find(id);
        long n = beneficiaries.countByEtablissementId(id);
        if (n > 0) throw new ApiException(HttpStatus.CONFLICT, "HAS_BENEFICIARIES", n);
        repo.delete(e);
        audit.log(me.email(), "ETABLISSEMENT_DELETED", "Etablissement", id, e.getNomAr());
    }

    private Etablissement find(Long id) {
        return repo.findWithRefs(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
    }

    private Category category(Long id) {
        return categories.findById(id).filter(Category::isActif).orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CATEGORIES"));
    }

    private static void fill(Etablissement e, Association a, Category c, String nom, EtablissementRequest r) {
        e.setAssociation(a);
        e.setCategory(c);
        e.setNomAr(nom);
        e.setTypeEtablissement(blank(r.typeEtablissement()));
        e.setNumeroLicence(blank(r.numeroLicence()));
    }

    private static String blank(String s) { return s == null || s.isBlank() ? null : Text.clean(s); }

    private EtablissementDto dtoWithLinks(Etablissement e, long count) {
        var l = catalog.linksOf(e.getId());
        return toDto(e, count, l.programmes().getOrDefault(e.getId(), List.of()), l.prestations().getOrDefault(e.getId(), List.of()));
    }

    static EtablissementDto toDto(Etablissement e, long beneficiaryCount, List<Long> programmeIds, List<Long> prestationIds) {
        return new EtablissementDto(e.getId(), e.getAssociation().getId(), e.getAssociation().getNomAr(), e.getProvince().getId(),
                e.getProvince().getNomFr(), e.getProvince().getNomAr(), e.getCategory().getId(), e.getNomAr(),
                e.getTypeEtablissement(), e.getNumeroLicence(), e.isActif(), beneficiaryCount, programmeIds, prestationIds);
    }
}
