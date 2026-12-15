-- Catalogue : programmes (rattachés à une catégorie) et prestations (rattachées à un programme), gérés par l'admin.
CREATE TABLE programmes (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  category_id BIGINT NOT NULL,
  nom_fr VARCHAR(255) NOT NULL,
  nom_ar VARCHAR(255) NOT NULL,
  actif BOOLEAN NOT NULL DEFAULT TRUE,
  CONSTRAINT fk_prog_cat FOREIGN KEY (category_id) REFERENCES categories(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE INDEX idx_prog_cat ON programmes (category_id);

CREATE TABLE prestations (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  programme_id BIGINT NOT NULL,
  nom_fr VARCHAR(255) NOT NULL,
  nom_ar VARCHAR(255) NOT NULL,
  actif BOOLEAN NOT NULL DEFAULT TRUE,
  CONSTRAINT fk_prest_prog FOREIGN KEY (programme_id) REFERENCES programmes(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE INDEX idx_prest_prog ON prestations (programme_id);

-- Programmes et prestations d'un établissement (plusieurs de chaque)
CREATE TABLE etablissement_programmes (
  etablissement_id BIGINT NOT NULL,
  programme_id BIGINT NOT NULL,
  PRIMARY KEY (etablissement_id, programme_id),
  CONSTRAINT fk_ep_etab FOREIGN KEY (etablissement_id) REFERENCES etablissements(id),
  CONSTRAINT fk_ep_prog FOREIGN KEY (programme_id) REFERENCES programmes(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE etablissement_prestations (
  etablissement_id BIGINT NOT NULL,
  prestation_id BIGINT NOT NULL,
  PRIMARY KEY (etablissement_id, prestation_id),
  CONSTRAINT fk_epr_etab FOREIGN KEY (etablissement_id) REFERENCES etablissements(id),
  CONSTRAINT fk_epr_prest FOREIGN KEY (prestation_id) REFERENCES prestations(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Subventions : une par établissement et par année
CREATE TABLE etablissement_subventions (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  etablissement_id BIGINT NOT NULL,
  annee SMALLINT NOT NULL,
  montant DECIMAL(14,2) NOT NULL,
  created_at DATETIME(3) NOT NULL,
  created_by VARCHAR(190),
  updated_at DATETIME(3) NOT NULL,
  updated_by VARCHAR(190),
  CONSTRAINT uq_subv_etab_annee UNIQUE (etablissement_id, annee),
  CONSTRAINT fk_subv_etab FOREIGN KEY (etablissement_id) REFERENCES etablissements(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Audits : plusieurs par établissement, avec recommandation et pièces jointes
CREATE TABLE etablissement_audits (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  etablissement_id BIGINT NOT NULL,
  recommandation TEXT NOT NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(3) NOT NULL,
  created_by VARCHAR(190),
  updated_at DATETIME(3) NOT NULL,
  updated_by VARCHAR(190),
  CONSTRAINT fk_audit_etab FOREIGN KEY (etablissement_id) REFERENCES etablissements(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE INDEX idx_audit_etab ON etablissement_audits (etablissement_id, deleted);

CREATE TABLE etablissement_audit_files (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  audit_id BIGINT NOT NULL,
  original_name VARCHAR(255) NOT NULL,
  content_type VARCHAR(100) NOT NULL,
  size_bytes BIGINT NOT NULL,
  storage_name VARCHAR(120) NOT NULL,
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(3) NOT NULL,
  created_by VARCHAR(190),
  CONSTRAINT fk_auditf_audit FOREIGN KEY (audit_id) REFERENCES etablissement_audits(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE INDEX idx_auditf_audit ON etablissement_audit_files (audit_id, deleted);
