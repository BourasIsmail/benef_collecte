-- Fiche détaillée (situation, parcours, besoins, insertion, sortie) pour les bénéficiaires des catégories
-- « enfants en situation difficile », « scolarisation » et « complexes ». NULL pour les autres.
ALTER TABLE beneficiaires ADD COLUMN fiche JSON NULL;
