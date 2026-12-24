package ma.entraide.suivi.service;

import ma.entraide.suivi.domain.Etablissement;
import ma.entraide.suivi.domain.Role;
import ma.entraide.suivi.repo.ProvinceRepository;
import ma.entraide.suivi.security.AppUserPrincipal;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Resolves what a user may see: which provinces and which domain.
 * Domain ALL = every category; EPS = every category except CAPE; CAPE = the CAPE category only.
 */
@Component
public class Scope {
    public static final String ALL = "ALL", EPS = "EPS", CAPE = "CAPE";

    private final ProvinceRepository provinces;

    public Scope(ProvinceRepository provinces) { this.provinces = provinces; }

    public record View(boolean all, List<Long> ids, String dom) {
        public boolean contains(Long provinceId) { return all || ids.contains(provinceId); }
        /** The category (by code) belongs to the user's domain. */
        public boolean domainOk(String categoryCode) {
            boolean cape = FicheCape.CODE.equals(categoryCode);
            return switch (dom) { case CAPE -> cape; case EPS -> !cape; default -> true; };
        }
        public boolean sees(Etablissement e) {
            return contains(e.getProvince().getId()) && domainOk(e.getCategory() == null ? null : e.getCategory().getCode());
        }
    }

    public View of(AppUserPrincipal p) {
        String dom = domain(p.role());
        return switch (p.role()) {
            case ADMIN, ADMIN_EPS, ADMIN_CAPE -> new View(true, List.of(-1L), dom);
            case PROVINCE, PROVINCE_EPS, PROVINCE_CAPE, PROVINCE_CAPE_EPS -> new View(false, List.of(p.provinceId()), dom);
            case REGIONAL -> {
                List<Long> ids = provinces.findByRegionId(p.regionId()).stream().map(x -> x.getId()).toList();
                yield new View(false, ids.isEmpty() ? List.of(-1L) : ids, dom);
            }
        };
    }

    public static String domain(Role r) {
        return switch (r) { case ADMIN_EPS, PROVINCE_EPS -> EPS; case ADMIN_CAPE, PROVINCE_CAPE -> CAPE; default -> ALL; };
    }

    public static boolean canWrite(AppUserPrincipal p) { return p.role() != Role.REGIONAL; }
    /** Administrator of a perimeter (national, all or one domain): manages associations and établissements. */
    public static boolean isAdmin(AppUserPrincipal p) { return p.role() == Role.ADMIN || p.role() == Role.ADMIN_EPS || p.role() == Role.ADMIN_CAPE; }
    /** Who creates, changes and deletes associations and établissements: the administrators and, within their own province, the CAPE provincial accounts. */
    public static boolean manages(AppUserPrincipal p) { return isAdmin(p) || p.role() == Role.PROVINCE_CAPE || p.role() == Role.PROVINCE_CAPE_EPS; }
    /**
     * Combined provincial account (CAPE + EPS): sees both domains and registers beneficiaries in both, but, like the CAPE accounts,
     * only creates and changes associations and établissements of the CAPE domain.
     */
    public static boolean capeEps(AppUserPrincipal p) { return p.role() == Role.PROVINCE_CAPE_EPS; }
    /** Domain in which the caller may create, change or delete associations and établissements. */
    public String manageDomain(AppUserPrincipal p) { return capeEps(p) ? CAPE : of(p).dom(); }
    /** Province-level account (subject to the entry freeze). */
    public static boolean isProvince(AppUserPrincipal p) { return p.role() == Role.PROVINCE || p.role() == Role.PROVINCE_EPS || p.role() == Role.PROVINCE_CAPE || p.role() == Role.PROVINCE_CAPE_EPS; }
    /** Programmes and prestations of the établissements (the CAPE suivi records the prestations received). */
    public static boolean seesProgrammes(AppUserPrincipal p) { return true; }
    /** The CAPE suivi: not for the EPS accounts. */
    public static boolean seesSuivi(AppUserPrincipal p) { return !EPS.equals(domain(p.role())); }
}
