-- Personnel des établissements : agents de l'Entraide Nationale (importés de SUIVI RH, lecture seule) et personnel externe (saisi).
-- Pas de sexe ni de date de naissance côté SUIVI RH : ces colonnes sont facultatives.
CREATE TABLE personnel (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  categorie VARCHAR(10) NOT NULL,                 -- ENTRAIDE | EXTERNE
  type_personnel VARCHAR(30) NOT NULL,
  nom_complet_fr VARCHAR(255) NOT NULL,
  nom_complet_ar VARCHAR(255) NULL,
  nom VARCHAR(120) NULL,
  prenom VARCHAR(120) NULL,
  cin VARCHAR(20) NULL,
  sexe CHAR(1) NULL,
  date_naissance DATE NULL,
  lieu_naissance VARCHAR(120) NULL,
  situation_familiale VARCHAR(20) NULL,
  nombre_enfants INT NULL,
  email VARCHAR(190) NULL,
  telephone VARCHAR(20) NULL,
  niveau_scolaire VARCHAR(20) NULL,
  diplome VARCHAR(30) NULL,
  ppr VARCHAR(40) NULL,                           -- identifiant SUIVI RH
  matricule VARCHAR(40) NULL,
  grade_ar VARCHAR(255) NULL,
  grade_fr VARCHAR(255) NULL,
  echelle VARCHAR(40) NULL,
  etablissement_id BIGINT NOT NULL,
  programme_id BIGINT NULL,
  prestation_id BIGINT NULL,
  date_affectation DATE NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  created_by VARCHAR(190) NULL,
  updated_at DATETIME(3) NULL,
  updated_by VARCHAR(190) NULL,
  CONSTRAINT uq_personnel_ppr UNIQUE (ppr),
  CONSTRAINT uq_personnel_cin UNIQUE (cin),
  CONSTRAINT fk_pers_etab FOREIGN KEY (etablissement_id) REFERENCES etablissements(id),
  CONSTRAINT fk_pers_prog FOREIGN KEY (programme_id) REFERENCES programmes(id),
  CONSTRAINT fk_pers_prest FOREIGN KEY (prestation_id) REFERENCES prestations(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
CREATE INDEX idx_pers_etab ON personnel (etablissement_id);
