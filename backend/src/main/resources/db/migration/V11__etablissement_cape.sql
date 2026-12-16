-- Un établissement peut être un centre CAPE sans être de la catégorie CAPE (exceptions) : indicateur propre à l'établissement.
-- Les établissements de la catégorie CAPE le sont d'office.
ALTER TABLE etablissements ADD COLUMN cape BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE etablissements e JOIN categories c ON c.id = e.category_id SET e.cape = TRUE WHERE c.code = 'cape';
