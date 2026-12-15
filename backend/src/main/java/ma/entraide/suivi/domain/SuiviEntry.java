package ma.entraide.suivi.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity @Table(name = "suivi_entries") @Getter @Setter
public class SuiviEntry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "beneficiary_id") private Beneficiary beneficiary;
    private String type;
    @Column(name = "entry_date") private LocalDate entryDate;
    @JdbcTypeCode(SqlTypes.JSON) private String data;
    private boolean deleted;
    @Column(name = "created_at") private LocalDateTime createdAt;
    @Column(name = "created_by") private String createdBy;
    @Column(name = "updated_at") private LocalDateTime updatedAt;
    @Column(name = "updated_by") private String updatedBy;

    @PrePersist void onCreate() { createdAt = updatedAt = LocalDateTime.now(); }
    @PreUpdate void onUpdate() { updatedAt = LocalDateTime.now(); }
}
