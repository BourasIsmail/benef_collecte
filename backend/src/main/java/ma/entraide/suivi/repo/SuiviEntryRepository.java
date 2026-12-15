package ma.entraide.suivi.repo;

import ma.entraide.suivi.domain.SuiviEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SuiviEntryRepository extends JpaRepository<SuiviEntry, Long> {
    @Query("select s from SuiviEntry s where s.beneficiary.id = :bid and s.type = :type and s.deleted = false "
            + "order by coalesce(s.entryDate, cast(s.createdAt as date)) desc, s.id desc")
    List<SuiviEntry> findActive(@Param("bid") Long beneficiaryId, @Param("type") String type);

    @Query("select s.type, count(s) from SuiviEntry s where s.beneficiary.id = :bid and s.deleted = false group by s.type")
    List<Object[]> countByType(@Param("bid") Long beneficiaryId);
}
