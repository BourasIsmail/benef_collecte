package ma.entraide.suivi.repo;

import ma.entraide.suivi.domain.Association;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface AssociationRepository extends JpaRepository<Association, Long> {
    boolean existsByProvinceIdAndNomAr(Long provinceId, String nomAr);
    boolean existsByProvinceIdAndNomArAndIdNot(Long provinceId, String nomAr, Long id);

    @Query("select a from Association a join fetch a.province p where a.systeme = false and (:all = true or p.id in :ids) and (:dom = 'ALL' or not exists (select 1 from Etablissement x where x.association = a) or exists (select 1 from Etablissement x where x.association = a and ((:dom = 'CAPE' and x.category.code = 'cape') or (:dom = 'EPS' and x.category.code <> 'cape')))) order by p.nomFr, a.nomAr")
    List<Association> findScoped(@Param("all") boolean all, @Param("ids") Collection<Long> ids, @Param("dom") String dom);

    @Query("select distinct e.association.id from Etablissement e where e.category.id = :cat and e.actif = true")
    java.util.Set<Long> idsWithCategory(@Param("cat") Long categoryId);

    @Query("select count(a) > 0 from Association a where a.id = :id and (:dom = 'ALL' or not exists (select 1 from Etablissement x where x.association = a) or exists (select 1 from Etablissement x where x.association = a and ((:dom = 'CAPE' and x.category.code = 'cape') or (:dom = 'EPS' and x.category.code <> 'cape'))))")
    boolean inDomain(@Param("id") Long id, @Param("dom") String dom);

    java.util.Optional<Association> findByProvinceIdAndSystemeTrue(Long provinceId);

    @Query("select a from Association a join fetch a.province where a.id = :id")
    java.util.Optional<Association> findWithProvince(@Param("id") Long id);

    @Query("select e.association.id, count(e) from Etablissement e where e.actif = true and (:all = true or e.association.province.id in :ids) and (:dom = 'ALL' or (:dom = 'CAPE' and e.category.code = 'cape') or (:dom = 'EPS' and e.category.code <> 'cape')) group by e.association.id")
    List<Object[]> countEtablissements(@Param("all") boolean all, @Param("ids") Collection<Long> ids, @Param("dom") String dom);

    @Query("select e.association.id, count(b) from Beneficiary b join b.etablissement e where b.statut = 'ACTIF' and (:all = true or e.association.province.id in :ids) and (:dom = 'ALL' or (:dom = 'CAPE' and e.category.code = 'cape') or (:dom = 'EPS' and e.category.code <> 'cape')) group by e.association.id")
    List<Object[]> countBeneficiaries(@Param("all") boolean all, @Param("ids") Collection<Long> ids, @Param("dom") String dom);
}
