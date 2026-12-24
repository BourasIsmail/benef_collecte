package ma.entraide.suivi.web;

import jakarta.validation.constraints.*;
import ma.entraide.suivi.domain.Role;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class Dtos {
    private Dtos() {}

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {}
    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank String newPassword) {}
    public record Me(Long id, String email, Role role, boolean mustChangePassword, Long provinceId, String provinceNomFr,
                     String provinceNomAr, Long regionId, String regionNomFr, String regionNomAr, boolean entryOpen) {}

    public record EntryState(boolean open) {}

    public record RegionDto(Long id, String code, String nomFr, String nomAr) {}
    public record ProvinceDto(Long id, String code, Long regionId, String nomFr, String nomAr) {}
    public record CategoryDto(Long id, String code, String nomFr, String nomAr) {}
    public record RefData(List<RegionDto> regions, List<ProvinceDto> provinces, List<CategoryDto> categories) {}

    // ---- associations & établissements (read: everybody in scope; write: ADMIN only)
    public record AssociationRequest(@NotNull Long provinceId, @NotBlank @Size(max = 255) String nomAr) {}
    public record AssociationDto(Long id, Long provinceId, String provinceNomFr, String provinceNomAr, String nomAr,
                                 long etablissementCount, long beneficiaryCount) {}

    public record EtablissementRequest(Long associationId, Long provinceId, @NotNull Long categoryId,
                                       @NotBlank @Size(max = 255) String nomAr, @Size(max = 255) String typeEtablissement,
                                       @Size(max = 40) String numeroLicence, List<Long> programmeIds, List<Long> prestationIds,
                                       String nomFr, String code, String telephone, String fax, String adresse, Long responsableId, String milieu,
                                       String typeLocal, String utilisation, Boolean loyer, String loyerPayeur, java.math.BigDecimal loyerMontant,
                                       String etatConstruction, java.math.BigDecimal latitude, java.math.BigDecimal longitude, Boolean ficheDetaillee,
                                       String responsablePpr, Long responsableSuiviRhProvinceId, Long communeId) {}
    public record EtablissementDto(Long id, Long associationId, String associationNom, Long provinceId, String provinceNomFr,
                                   String provinceNomAr, Long categoryId, String nomAr, String typeEtablissement,
                                   String numeroLicence, boolean actif, long beneficiaryCount, List<Long> programmeIds, List<Long> prestationIds,
                                   String nomFr, String code, String telephone, String fax, String adresse, Long responsableId, String responsableNom, String milieu,
                                   String typeLocal, String utilisation, Boolean loyer, String loyerPayeur, java.math.BigDecimal loyerMontant,
                                   String etatConstruction, java.math.BigDecimal latitude, java.math.BigDecimal longitude, Boolean ficheDetaillee, boolean associationSysteme, Long communeId, String communeNom) {}

    // ---- beneficiaries (a beneficiary belongs to an établissement)
    public record BeneficiaryRequest(
            @NotNull Long etablissementId,
            @NotBlank @Size(max = 120) String nomFr, @NotBlank @Size(max = 120) String prenomFr,
            @NotBlank @Size(max = 120) String nomAr, @NotBlank @Size(max = 120) String prenomAr,
            @NotNull @PastOrPresent LocalDate dateNaissance,
            @NotNull @Pattern(regexp = "[FM]") String sexe,
            @Size(max = 20) String cin, boolean confirmDuplicate,
            @NotNull Boolean handicap, @Size(max = 20) String handicapType,
            @jakarta.validation.Valid ma.entraide.suivi.service.Fiche fiche,
            @jakarta.validation.Valid ma.entraide.suivi.service.FicheCape ficheCape) {}
    public record BeneficiaryDto(Long id, Long etablissementId, String etablissementNom, Long associationId, String associationNom,
                                 Long provinceId, String provinceNomFr, String provinceNomAr, String nomFr, String prenomFr,
                                 String nomAr, String prenomAr, LocalDate dateNaissance, String sexe, String cin,
                                 ma.entraide.suivi.service.Fiche fiche, boolean ficheRequise, ma.entraide.suivi.service.FicheCape ficheCape, String categoryCode, boolean suiviAvailable,
                                 String orientePar, java.time.LocalDate orienteLe, Boolean handicap, String handicapType) {}
    public record AssignmentDto(Long id, Long etablissementId, String etablissementNom, String associationNom, String provinceNomFr, String provinceNomAr,
                                String categoryNomFr, String categoryNomAr, String categoryCode, java.time.LocalDate startDate, java.time.LocalDate endDate,
                                Object fiche, String createdBy) {}
    public record SuiviFileDto(Long id, String name, String contentType, long size, java.time.LocalDateTime createdAt) {}
    public record SuiviEntryDto(Long id, String type, java.time.LocalDate entryDate, java.util.Map<String, String> data, List<SuiviFileDto> files,
                                java.time.LocalDateTime createdAt, String createdBy, java.time.LocalDateTime updatedAt, String updatedBy) {}
    public record SuiviRequest(java.util.Map<String, String> data) {}
    public record AnomalyDto(Long id, String nomFr, String prenomFr, String nomAr, String prenomAr, String etablissementNom,
                             String associationNom, String provinceNomFr, String provinceNomAr, List<String> missing) {}
    public record AnomalyField(String field, long count) {}
    /** total = beneficiaries with at least one missing required field; items = the first `limit` of them. */
    public record AnomalyReport(long total, long checked, List<AnomalyField> byField, List<AnomalyDto> items) {}
    public record PageDto<T>(List<T> items, long total, int page, int size) {}
    public record CheckRequest(@NotBlank String nomFr, @NotBlank String prenomFr, @NotNull LocalDate dateNaissance, Long excludeId) {}

    public record UserDto(Long id, String email, Role role, String provinceNomFr, String regionNomFr, boolean enabled,
                          boolean mustChangePassword, LocalDateTime lastLogin) {}
    public record EnabledRequest(boolean enabled) {}
    public record AuditDto(Long id, LocalDateTime at, String userEmail, String action, String entity, Long entityId, String details) {}

    public record Count(String label, String labelAr, long count) {}
    public record LatestDto(Long id, String nomFr, String prenomFr, String sexe, String etablissementNom) {}
    public record Stats(long total, long girls, long boys, long associations, long etablissements, long provinces,
                        List<Count> byProvince, List<Count> byEtablissement, List<Count> ageBands,
                        List<Count> etablissementsByCategory, List<Count> beneficiariesByCategory, List<LatestDto> latest) {}
}
