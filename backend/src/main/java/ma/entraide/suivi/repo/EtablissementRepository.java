package ma.entraide.suivi.repo;

import ma.entraide.suivi.domain.Etablissement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface EtablissementRepository extends JpaRepository<Etablissement, Long> {
    @Query("select e from Etablissement e join fetch e.association a join fetch a.province p join fetch e.category c "
            + "where (:all = true or p.id in :ids) and (:dom = 'ALL' or (:dom = 'CAPE' and e.category.code = 'cape') or (:dom = 'EPS' and e.category.code <> 'cape')) order by p.nomFr, a.nomAr, e.nomAr")
    List<Etablissement> findScoped(@Param("all") boolean all, @Param("ids") Collection<Long> ids, @Param("dom") String dom);

    @Query("select e from Etablissement e join fetch e.association a join fetch a.province join fetch e.category where e.id = :id")
    java.util.Optional<Etablissement> findWithRefs(@Param("id") Long id);

    boolean existsByAssociationIdAndNomAr(Long associationId, String nomAr);
    boolean existsByAssociationIdAndNomArAndIdNot(Long associationId, String nomAr, Long id);
    long countByAssociationId(Long associationId);

    @Query("select b.etablissement.id, count(b) from Beneficiary b where b.statut = 'ACTIF' group by b.etablissement.id")
    List<Object[]> countActiveBeneficiaries();
}
