-- Catégorie CAPE / UPE, et association technique "Entraide Nationale" (une par province, masquée) pour les centres CAPE sans association.
UPDATE categories SET nom_fr = 'Centres d''accompagnement et de protection de l''enfance (CAPE) / UPE', nom_ar = 'مراكز مواكبة و حماية الطفولة (CAPE) / UPE' WHERE code = 'cape';
ALTER TABLE associations ADD COLUMN systeme BOOLEAN NOT NULL DEFAULT FALSE;
