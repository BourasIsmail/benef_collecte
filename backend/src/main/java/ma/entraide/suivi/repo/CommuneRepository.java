package ma.entraide.suivi.repo;

import ma.entraide.suivi.domain.Commune;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CommuneRepository extends JpaRepository<Commune, Long> {
    List<Commune> findByProvinceIdOrderByNomAr(Long provinceId);
}
