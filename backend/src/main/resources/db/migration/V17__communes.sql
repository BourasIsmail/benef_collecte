-- Communes (référentiel : province -> communes) ; chaque établissement est rattaché à une commune de sa province.
CREATE TABLE communes (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  province_id BIGINT NOT NULL,
  nom_ar VARCHAR(120) NOT NULL,
  CONSTRAINT fk_commune_province FOREIGN KEY (province_id) REFERENCES provinces(id),
  CONSTRAINT uq_commune UNIQUE (province_id, nom_ar)
);
ALTER TABLE etablissements ADD COLUMN commune_id BIGINT NULL,
  ADD CONSTRAINT fk_etab_commune FOREIGN KEY (commune_id) REFERENCES communes(id);
