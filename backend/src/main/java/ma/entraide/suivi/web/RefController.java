package ma.entraide.suivi.web;

import ma.entraide.suivi.repo.CategoryRepository;
import ma.entraide.suivi.repo.ProvinceRepository;
import ma.entraide.suivi.repo.RegionRepository;
import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.service.Scope;
import ma.entraide.suivi.web.Dtos.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ref")
public class RefController {
    private final RegionRepository regions;
    private final ProvinceRepository provinces;
    private final CategoryRepository categories;
    private final Scope scope;

    private final ma.entraide.suivi.repo.CommuneRepository communes;

    public RefController(RegionRepository regions, ProvinceRepository provinces, CategoryRepository categories, Scope scope, ma.entraide.suivi.repo.CommuneRepository communes) {
        this.communes = communes; this.regions = regions; this.provinces = provinces; this.categories = categories; this.scope = scope;
    }

    public record CommuneDto(Long id, Long provinceId, String nomAr, Double minLng, Double maxLng, Double minLat, Double maxLat, boolean hasShape) {}

    private static Double d(java.math.BigDecimal v) { return v == null ? null : v.doubleValue(); }

    /** Communes of a province of the caller's perimeter. */
    @GetMapping("/communes")
    @Transactional(readOnly = true)
    public java.util.List<CommuneDto> communes(@AuthenticationPrincipal AppUserPrincipal me, @org.springframework.web.bind.annotation.RequestParam Long provinceId) {
        if (!scope.of(me).contains(provinceId)) return java.util.List.of();
        return communes.findByProvinceIdOrderByNomAr(provinceId).stream().map(c -> new CommuneDto(c.getId(), provinceId, c.getNomAr(), d(c.getMinLng()), d(c.getMaxLng()), d(c.getMinLat()), d(c.getMaxLat()), c.getShape() != null)).toList();
    }

    /** Outline (GeoJSON geometry) of a commune of the caller's perimeter. */
    @GetMapping(value = "/communes/{id}/shape", produces = "application/json")
    @Transactional(readOnly = true)
    public org.springframework.http.ResponseEntity<String> shape(@AuthenticationPrincipal AppUserPrincipal me, @org.springframework.web.bind.annotation.PathVariable Long id) {
        var c = communes.findById(id).filter(x -> scope.of(me).contains(x.getProvince().getId()) && x.getShape() != null);
        return c.map(x -> org.springframework.http.ResponseEntity.ok().header("Cache-Control", "private, max-age=86400").body(x.getShape()))
                .orElseGet(() -> org.springframework.http.ResponseEntity.notFound().build());
    }

    /** Reference lists, limited to the caller's perimeter. */
    @GetMapping
    @Transactional(readOnly = true)
    public RefData get(@AuthenticationPrincipal AppUserPrincipal me) {
        var v = scope.of(me);
        var provs = provinces.findAll().stream().filter(p -> v.contains(p.getId())).toList();
        var regionIds = provs.stream().map(p -> p.getRegion().getId()).collect(java.util.stream.Collectors.toSet());
        return new RefData(
                regions.findAll().stream().filter(r -> regionIds.contains(r.getId()))
                        .map(r -> new RegionDto(r.getId(), r.getCode(), r.getNomFr(), r.getNomAr())).toList(),
                provs.stream().map(p -> new ProvinceDto(p.getId(), p.getCode(), p.getRegion().getId(), p.getNomFr(), p.getNomAr())).toList(),
                categories.findAll().stream().filter(c -> c.isActif() && v.domainOk(c.getCode())).map(c -> new CategoryDto(c.getId(), c.getCode(), c.getNomFr(), c.getNomAr())).toList());
    }
}
