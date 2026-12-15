package ma.entraide.suivi.repo;

import ma.entraide.suivi.domain.BeneficiaryAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AssignmentRepository extends JpaRepository<BeneficiaryAssignment, Long> {
    List<BeneficiaryAssignment> findByBeneficiaryIdOrderByStartDateDescIdDesc(Long beneficiaryId);
    Optional<BeneficiaryAssignment> findFirstByBeneficiaryIdAndEndDateIsNullOrderByIdDesc(Long beneficiaryId);
    boolean existsByBeneficiaryIdAndCategoryCode(Long beneficiaryId, String categoryCode);
}
