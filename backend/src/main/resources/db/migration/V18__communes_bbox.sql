-- Rectangle englobant de chaque commune : les coordonnées d'un établissement doivent y rester.
ALTER TABLE communes ADD COLUMN min_lng DECIMAL(9,6) NULL, ADD COLUMN max_lng DECIMAL(9,6) NULL,
  ADD COLUMN min_lat DECIMAL(9,6) NULL, ADD COLUMN max_lat DECIMAL(9,6) NULL;
