-- Administrative status of the external staff (association, other sector, promotion nationale, foreign volunteer)
ALTER TABLE personnel
  ADD COLUMN statut_administratif VARCHAR(30) NULL,
  ADD COLUMN statut_secteur VARCHAR(190) NULL,
  ADD COLUMN statut_organisme VARCHAR(190) NULL;
