-- Historique des affectations : un bénéficiaire qui change d'établissement garde la trace de chaque passage
-- (dates, établissement, catégorie et copie de la fiche telle qu'elle était à son départ).
CREATE TABLE beneficiary_assignments (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  beneficiary_id BIGINT NOT NULL,
  etablissement_id BIGINT NOT NULL,
  category_code VARCHAR(60) NULL,
  start_date DATE NOT NULL,
  end_date DATE NULL,                    -- NULL = affectation en cours
  fiche JSON NULL,                       -- copie de la fiche à la sortie (affectations terminées)
  created_at DATETIME(3) NOT NULL,
  created_by VARCHAR(190),
  CONSTRAINT fk_assign_benef FOREIGN KEY (beneficiary_id) REFERENCES beneficiaires(id),
  CONSTRAINT fk_assign_etab FOREIGN KEY (etablissement_id) REFERENCES etablissements(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE INDEX idx_assign_benef ON beneficiary_assignments (beneficiary_id, end_date);

-- Affectation en cours de chaque bénéficiaire existant
INSERT INTO beneficiary_assignments (beneficiary_id, etablissement_id, category_code, start_date, end_date, created_at, created_by)
SELECT b.id, b.etablissement_id, c.code, DATE(b.created_at), NULL, NOW(3), 'migration'
FROM beneficiaires b
JOIN etablissements e ON e.id = b.etablissement_id
JOIN categories c ON c.id = e.category_id;
