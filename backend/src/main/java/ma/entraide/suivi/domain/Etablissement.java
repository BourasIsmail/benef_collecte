package ma.entraide.suivi.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity @Table(name = "etablissements") @Getter @Setter
public class Etablissement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "association_id") private Association association;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "category_id") private Category category;
    @Column(name = "nom_ar") private String nomAr;
    @Column(name = "type_etablissement") private String typeEtablissement;
    @Column(name = "numero_licence") private String numeroLicence;
    @Column(name = "nom_fr") private String nomFr;
    private String code;
    private String telephone;
    private String fax;
    private String adresse;
    @Column(name = "responsable_id") private Long responsableId;
    private String milieu;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "commune_id") private Commune commune;
    @Column(name = "type_local") private String typeLocal;
    private String utilisation;
    private Boolean loyer;
    @Column(name = "loyer_payeur") private String loyerPayeur;
    @Column(name = "loyer_montant") private java.math.BigDecimal loyerMontant;
    @Column(name = "etat_construction") private String etatConstruction;
    private java.math.BigDecimal latitude;
    private java.math.BigDecimal longitude;
    @Column(name = "fiche_detaillee") private boolean ficheDetaillee;
    private boolean actif = true;
    @Column(name = "created_at") private LocalDateTime createdAt;
    @Column(name = "updated_at") private LocalDateTime updatedAt;

    /** The province of an établissement is the province of its association. */
    public Province getProvince() { return association.getProvince(); }

    @PrePersist void onCreate() { createdAt = updatedAt = LocalDateTime.now(); }
    @PreUpdate void onUpdate() { updatedAt = LocalDateTime.now(); }
}
