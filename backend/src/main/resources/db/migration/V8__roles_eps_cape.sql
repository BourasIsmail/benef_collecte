-- Nouveaux rôles (ADMIN_EPS, ADMIN_CAPE, PROVINCE_EPS, PROVINCE_CAPE) : la colonne devait être élargie.
ALTER TABLE users MODIFY role VARCHAR(20) NOT NULL;
