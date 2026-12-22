-- Couverture sociale : RAMED devient AMO Tadamon dans les fiches CAPE (y compris les copies de l'historique des affectations).
UPDATE beneficiaires SET fiche = JSON_SET(fiche, '$.couvertureSociale', 'AMO_TADAMON') WHERE JSON_UNQUOTE(JSON_EXTRACT(fiche, '$.couvertureSociale')) = 'RAMED';
UPDATE beneficiary_assignments SET fiche = JSON_SET(fiche, '$.couvertureSociale', 'AMO_TADAMON') WHERE JSON_UNQUOTE(JSON_EXTRACT(fiche, '$.couvertureSociale')) = 'RAMED';
