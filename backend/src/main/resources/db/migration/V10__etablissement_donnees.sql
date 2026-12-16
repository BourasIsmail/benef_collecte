-- Données complémentaires des établissements (identification, local, loyer, localisation). Colonnes facultatives en base :
-- les établissements existants les complètent à leur prochaine modification.
ALTER TABLE etablissements
  ADD COLUMN nom_fr VARCHAR(255) NULL,
  ADD COLUMN code VARCHAR(40) NULL,
  ADD COLUMN telephone VARCHAR(20) NULL,
  ADD COLUMN fax VARCHAR(20) NULL,
  ADD COLUMN adresse VARCHAR(255) NULL,
  ADD COLUMN responsable_id BIGINT NULL,
  ADD COLUMN milieu VARCHAR(10) NULL,
  ADD COLUMN type_local VARCHAR(20) NULL,
  ADD COLUMN utilisation VARCHAR(20) NULL,
  ADD COLUMN loyer BOOLEAN NULL,
  ADD COLUMN loyer_payeur VARCHAR(255) NULL,
  ADD COLUMN loyer_montant DECIMAL(12,2) NULL,
  ADD COLUMN etat_construction VARCHAR(10) NULL,
  ADD COLUMN latitude DECIMAL(9,6) NULL,
  ADD COLUMN longitude DECIMAL(9,6) NULL,
  ADD CONSTRAINT fk_etab_responsable FOREIGN KEY (responsable_id) REFERENCES personnel(id) ON DELETE SET NULL;
