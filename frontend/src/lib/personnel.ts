export const PERSONNEL_TYPES = ['DIRECTEUR', 'EDUCATEUR', 'ASSISTANT_SOCIAL', 'ENSEIGNANT', 'ANIMATEUR', 'PSYCHOLOGUE', 'MEDECIN_INFIRMIER', 'AGENT_ADMINISTRATIF', 'AGENT_SERVICE', 'AUTRE'];
export const SITUATIONS = ['CELIBATAIRE', 'MARIE', 'DIVORCE', 'VEUF'];
export const STATUTS = ['ASSOCIATION', 'AUTRE_SECTEUR', 'PROMOTION_NATIONALE', 'VOLONTAIRE_ETRANGER'];
export const NIVEAUX = ['AUCUN', 'PRIMAIRE', 'COLLEGE', 'LYCEE', 'BAC', 'BAC2', 'BAC3', 'BAC5', 'DOCTORAT'];
export const DIPLOMES = ['AUCUN', 'CERTIFICAT', 'TECHNICIEN', 'TECHNICIEN_SUPERIEUR', 'LICENCE', 'MASTER', 'INGENIEUR', 'DOCTORAT', 'AUTRE'];

/** Lower case, no accents/diacritics, no spaces or punctuation: to match a province name across two systems. */
export const normName = (s?: string) => (s ?? '').normalize('NFD').replace(/[̀-ͯـً-ٟ]/g, '').toLowerCase().replace(/[^\p{L}\p{N}]/gu, '');
