-- Nouvelle catégorie : centres d'accompagnement et de protection de l'enfance (CAPE).
-- Créée par migration (et non par seed/categories.json) pour exister aussi bien sur une base neuve que sur une base déjà en production.
INSERT INTO categories (code, nom_fr, nom_ar, actif)
SELECT 'cape', 'Centres d''accompagnement et de protection de l''enfance (CAPE)', 'مراكز مواكبة و حماية الطفولة (CAPE)', TRUE
WHERE NOT EXISTS (SELECT 1 FROM categories WHERE code = 'cape');
