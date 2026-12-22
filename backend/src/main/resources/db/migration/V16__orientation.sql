-- Orientation : le bénéficiaire reste connu comme « orienté par » le centre CAPE d'origine après son affectation à l'établissement d'accueil.
ALTER TABLE beneficiaires ADD COLUMN oriente_par_id BIGINT NULL, ADD COLUMN oriente_le DATE NULL,
  ADD CONSTRAINT fk_benef_oriente_par FOREIGN KEY (oriente_par_id) REFERENCES etablissements(id);
