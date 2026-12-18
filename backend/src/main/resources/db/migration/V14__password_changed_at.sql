-- Renouvellement du mot de passe tous les 6 mois : date du dernier changement (délai de grâce de 6 mois pour les comptes existants).
ALTER TABLE users ADD COLUMN password_changed_at DATETIME(3) NULL;
UPDATE users SET password_changed_at = NOW(3);
