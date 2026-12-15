package ma.entraide.suivi.repo;

import ma.entraide.suivi.domain.SuiviFile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface SuiviFileRepository extends JpaRepository<SuiviFile, Long> {
    List<SuiviFile> findByEntryIdInAndDeletedFalseOrderByIdAsc(Collection<Long> entryIds);
    long countByEntryIdAndDeletedFalse(Long entryId);
}
