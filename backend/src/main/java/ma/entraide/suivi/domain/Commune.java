package ma.entraide.suivi.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "communes") @Getter @Setter
public class Commune {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "province_id") private Province province;
    @Column(name = "nom_ar") private String nomAr;
    @Column(name = "min_lng") private java.math.BigDecimal minLng;
    @Column(name = "max_lng") private java.math.BigDecimal maxLng;
    @Column(name = "min_lat") private java.math.BigDecimal minLat;
    @Column(name = "max_lat") private java.math.BigDecimal maxLat;
    @Column(name = "hcp_code") private String hcpCode;
    @Column(columnDefinition = "LONGTEXT") private String shape;
}
