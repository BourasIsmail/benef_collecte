-- Exception: an établissement outside the 3 categories that ask the detailed fiche can still be flagged to ask it.
ALTER TABLE etablissements ADD COLUMN fiche_detaillee BOOLEAN NOT NULL DEFAULT FALSE;
