-- Réglages globaux de l'application (clé / valeur).
CREATE TABLE app_settings (
  name VARCHAR(60) PRIMARY KEY,
  value VARCHAR(200) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Saisie ouverte aux comptes provinciaux (false = lecture seule pour les provinces).
INSERT INTO app_settings (name, value) VALUES ('province_entry_open', 'true');
