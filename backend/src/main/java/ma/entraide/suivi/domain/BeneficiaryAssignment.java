package ma.entraide.suivi.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** One stay of a beneficiary in an établissement (open while endDate is null). */
@Entity @Table(name = "beneficiary_assignments") @Getter @Setter
public class BeneficiaryAssignment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "beneficiary_id") private Long beneficiaryId;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "etablissement_id") private Etablissement etablissement;
    @Column(name = "category_code") private String categoryCode;
    @Column(name = "start_date") private LocalDate startDate;
    @Column(name = "end_date") private LocalDate endDate;
    @JdbcTypeCode(SqlTypes.JSON) private String fiche;
    @Column(name = "created_at") private LocalDateTime createdAt;
    @Column(name = "created_by") private String createdBy;

    @PrePersist void onCreate() { createdAt = LocalDateTime.now(); }
}
