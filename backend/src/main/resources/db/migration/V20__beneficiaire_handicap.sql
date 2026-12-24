-- Handicap du bénéficiaire (question posée à tous) : oui/non et, si oui, le type. NULL = non renseigné (anciennes données).
ALTER TABLE beneficiaires ADD COLUMN handicap TINYINT(1) NULL, ADD COLUMN handicap_type VARCHAR(20) NULL;
