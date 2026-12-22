-- Contour réel des communes (GeoJSON MultiPolygon, source OpenStreetMap / HCP) et code HCP.
ALTER TABLE communes ADD COLUMN hcp_code VARCHAR(12) NULL, ADD COLUMN shape LONGTEXT NULL;
