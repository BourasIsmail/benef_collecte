package ma.entraide.suivi.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity @Table(name = "suivi_files") @Getter @Setter
public class SuiviFile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "entry_id") private SuiviEntry entry;
    @Column(name = "original_name") private String originalName;
    @Column(name = "content_type") private String contentType;
    @Column(name = "size_bytes") private long sizeBytes;
    @Column(name = "storage_name") private String storageName;
    private boolean deleted;
    @Column(name = "created_at") private LocalDateTime createdAt;
    @Column(name = "created_by") private String createdBy;

    @PrePersist void onCreate() { createdAt = LocalDateTime.now(); }
}
