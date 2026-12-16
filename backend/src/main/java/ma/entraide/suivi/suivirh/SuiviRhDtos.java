package ma.entraide.suivi.suivirh;

import java.time.LocalDate;
import java.util.List;

public final class SuiviRhDtos {
    private SuiviRhDtos() {}
    public record Province(long id, String nameAr, String nameFr) {}
    public record Person(String ppr, String matricule, String nameAr, String nameFr, String gradeAr, String gradeFr, String echelle, boolean alreadyImported) {
        public Person withImported(boolean b) { return new Person(ppr, matricule, nameAr, nameFr, gradeAr, gradeFr, echelle, b); }
    }
    public record Status(boolean configured) {}
    public record PersonRef(String ppr) {}
    public record ImportRequest(Long etablissementId, String typePersonnel, Long suiviRhProvinceId, List<PersonRef> persons,
                                Long programmeId, Long prestationId, LocalDate dateAffectation) {}
    public record Skipped(String ppr, String reason) {}
    public record ImportResult(int created, List<Skipped> skipped) {}
}
