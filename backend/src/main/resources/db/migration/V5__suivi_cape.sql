-- Suivi des bénéficiaires CAPE : sous-dossiers historiques (plusieurs entrées dans le temps) et pièces jointes.
CREATE TABLE suivi_entries (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  beneficiary_id BIGINT NOT NULL,
  type VARCHAR(20) NOT NULL,            -- MEDICAL, SOCIAL, JUDICIAIRE, SCOLAIRE, ACCOMPAGNEMENT, BESOIN
  entry_date DATE NULL,                 -- date principale de l'entrée (pour le tri), si le type en a une
  data JSON NOT NULL,                   -- champs de l'entrée (clés propres à chaque type)
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(3) NOT NULL,
  created_by VARCHAR(190),
  updated_at DATETIME(3) NOT NULL,
  updated_by VARCHAR(190),
  CONSTRAINT fk_suivi_benef FOREIGN KEY (beneficiary_id) REFERENCES beneficiaires(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE INDEX idx_suivi_benef_type ON suivi_entries (beneficiary_id, type, deleted);

CREATE TABLE suivi_files (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  entry_id BIGINT NOT NULL,
  original_name VARCHAR(255) NOT NULL,
  content_type VARCHAR(60) NOT NULL,
  size_bytes BIGINT NOT NULL,
  storage_name VARCHAR(80) NOT NULL,    -- chemin relatif sous APP_FILES_DIR (jamais dérivé du nom envoyé)
  deleted BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(3) NOT NULL,
  created_by VARCHAR(190),
  CONSTRAINT fk_suivi_file_entry FOREIGN KEY (entry_id) REFERENCES suivi_entries(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE INDEX idx_suivi_file_entry ON suivi_files (entry_id, deleted);
