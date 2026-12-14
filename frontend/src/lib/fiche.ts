import { Lang } from './i18n';

/** Detailed record (fiche) of the beneficiaries of the categories enfants-difficiles, scolarisation and complexes. */
export interface Fiche {
  lieuNaissance: string; dateAdhesion: string;
  rnp: boolean | null; rsu: boolean | null;
  situationSociale: string; jugementAbandon: boolean | null; liensFamiliaux: boolean | null;
  handicap: boolean | null; handicapType: string; handicapDegre: string; handicapDetails: string;
  niveauScolaire: string; poursuitEtudes: boolean | null; diplomes: string[];
  situationBeneficiaire: string; besoins: string[];
  serviceMilitaire: boolean | null; antecedentsJudiciaires: boolean | null; soutienInsertion: boolean | null; propositionsEquipe: string;
  sortiRetour: boolean | null; dateSortie: string; demandeAvantSortie: string;
  typeOrphelin: string; natureSoutien: string[];
}

export const emptyFiche: Fiche = {
  lieuNaissance: '', dateAdhesion: '', rnp: null, rsu: null, situationSociale: '', jugementAbandon: null, liensFamiliaux: null,
  handicap: null, handicapType: '', handicapDegre: '', handicapDetails: '', niveauScolaire: '', poursuitEtudes: null, diplomes: [],
  situationBeneficiaire: '', besoins: [], serviceMilitaire: null, antecedentsJudiciaires: null, soutienInsertion: null, propositionsEquipe: '',
  sortiRetour: null, dateSortie: '', demandeAvantSortie: '', typeOrphelin: '', natureSoutien: [],
};

/** Server JSON (nulls) -> form state (empty strings). */
export function toFormFiche(f?: Partial<Record<keyof Fiche, unknown>> | null): Fiche {
  const o: Record<string, unknown> = { ...emptyFiche };
  if (f) for (const k of Object.keys(emptyFiche)) { const v = (f as Record<string, unknown>)[k]; if (v !== null && v !== undefined) o[k] = v; }
  return o as unknown as Fiche;
}

/** Form state -> request body ('' -> null). */
export function toBody(f: Fiche) {
  const o: Record<string, unknown> = {};
  for (const [k, v] of Object.entries(f)) o[k] = v === '' ? null : v;
  return o;
}

type Opt = { v: string; fr: string; ar: string };
export const SOCIAL: Opt[] = [
  { v: 'ABANDONNE', fr: 'Abandonné(e)', ar: 'مهمل(ة)' }, { v: 'DIFFICILE', fr: 'En situation difficile', ar: 'في وضعية صعبة' }, { v: 'ORPHELIN', fr: 'Orphelin(e)', ar: 'يتيم(ة)' },
];
export const NIVEAUX: Opt[] = [
  { v: 'NON_SCOLARISE', fr: 'Non scolarisé', ar: 'غير متمدرس' },
  { v: 'PRIMAIRE', fr: 'Primaire', ar: 'ابتدائي' },
  { v: 'COLLEGE', fr: 'Collège', ar: 'إعدادي' },
  { v: 'LYCEE', fr: 'Lycée (secondaire qualifiant)', ar: 'ثانوي تأهيلي' },
  { v: 'FORMATION_PRO', fr: 'Formation professionnelle', ar: 'تكوين مهني' },
  { v: 'LICENCE', fr: 'Licence', ar: 'الإجازة' },
  { v: 'MASTER', fr: 'Master', ar: 'الماستر' },
  { v: 'DOCTORAT', fr: 'Doctorat', ar: 'الدكتوراه' },
];
export const HANDICAP_TYPES: Opt[] = [
  { v: 'MOTEUR', fr: 'Motrice', ar: 'حركية' },
  { v: 'SENSORIEL', fr: 'Sensorielle', ar: 'حسية' },
  { v: 'MENTAL', fr: 'Mentale', ar: 'ذهنية' },
  { v: 'COMPOSE', fr: 'Composée', ar: 'مركبة' },
];
/** « Détails » of the handicap: a closed list for sensorial and mental handicaps, free text otherwise. */
export const HANDICAP_DETAILS: Record<string, Opt[]> = {
  SENSORIEL: [{ v: 'AUDITIF', fr: 'Auditif', ar: 'سمعي' }, { v: 'VISUEL', fr: 'Visuel', ar: 'بصري' }],
  MENTAL: [{ v: 'RETARD_MENTAL', fr: 'Retard mental', ar: 'تأخر ذهني' }, { v: 'AUTISME', fr: 'Autisme', ar: 'توحد' }, { v: 'TRISOMIE_21', fr: 'Trisomie 21', ar: 'تثلث صبغي 21' }],
};
export const HANDICAP_DEGRES: Opt[] = [
  { v: 'LEGER', fr: 'Légère', ar: 'خفيفة' },
  { v: 'MOYEN', fr: 'Moyenne', ar: 'متوسطة' },
  { v: 'PROFOND', fr: 'Profonde', ar: 'عميقة' },
];
export const SITUATIONS: Opt[] = [
  { v: 'INACTIF', fr: 'Sans activité scolaire, de formation ou professionnelle', ar: 'لا يمارس أي نشاط دراسي، تكويني أو مهني' }, { v: 'SCOLARISE', fr: 'Scolarisé(e)', ar: 'متمدرس' },
  { v: 'ACTIVITE_PRO', fr: 'Exerce une activité professionnelle', ar: 'يزاول نشاطا مهنيا' }, { v: 'FORMATION', fr: 'En formation qualifiante ou professionnelle', ar: 'يخضع للتكوين التأهيلي أو المهني' },
];
export const DIPLOMES: Opt[] = [
  { v: 'AUCUN', fr: 'Aucun diplôme', ar: 'بدون شهادة' }, { v: 'PRIMAIRE', fr: 'Certificat d’études primaires', ar: 'شهادة التعليم الابتدائي' }, { v: 'COLLEGE', fr: 'Brevet du collège', ar: 'شهادة السلك الإعدادي' },
  { v: 'FORMATION_PRO', fr: 'Diplôme de formation professionnelle', ar: 'دبلوم التكوين المهني' }, { v: 'BAC', fr: 'Baccalauréat', ar: 'شهادة البكالوريا' }, { v: 'LICENCE', fr: 'Licence', ar: 'شهادة الإجازة' },
  { v: 'MASTER', fr: 'Master', ar: 'شهادة الماستر' }, { v: 'DUT', fr: 'Diplôme universitaire de technologie', ar: 'دبلوم الدراسات الجامعية التطبيقية' }, { v: 'DEUG', fr: 'Diplôme d’études universitaires générales', ar: 'دبلوم الدراسات الجامعية العامة' },
  { v: 'INGENIEUR', fr: 'Diplôme d’ingénieur', ar: 'دبلوم مهندس' }, { v: 'SERVICE_MILITAIRE', fr: 'Diplôme du service militaire', ar: 'دبلوم التجنيد' }, { v: 'DOCTORAT', fr: 'Doctorat', ar: 'شهادة الدكتوراه' },
];
export const BESOINS: Opt[] = [
  { v: 'BOURSE_LOGEMENT', fr: 'Attribution d’une bourse de logement', ar: 'تخصيص منحة سكن' }, { v: 'AIDE_MATERIELLE', fr: 'Attribution d’une aide matérielle', ar: 'تخصيص دعم مادي' },
  { v: 'SOUTIEN_PSY', fr: 'Soutien et accompagnement psychologique', ar: 'الدعم والمواكبة النفسية' }, { v: 'ETAT_CIVIL', fr: 'Accompagnement pour l’état civil', ar: 'المواكبة من أجل التسجيل بالحالة المدنية' },
  { v: 'RSU', fr: 'Accompagnement pour l’inscription au RSU', ar: 'المواكبة من أجل التسجيل في RSU' }, { v: 'CIN', fr: 'Accompagnement pour l’obtention de la CIN', ar: 'المواكبة من أجل الحصول على بطاقة CIN' },
  { v: 'AMO', fr: 'Accompagnement pour l’obtention de la carte AMO', ar: 'المواكبة من أجل الحصول على بطاقة AMO' }, { v: 'ACTIVITE_GENERATRICE', fr: 'Financement d’une activité génératrice de revenus', ar: 'تمويل نشاط مدر للدخل' },
  { v: 'INSERTION_ECONOMIQUE', fr: 'Insertion économique structurée', ar: 'الإدماج الاقتصادي المهيكل' }, { v: 'FORMATION_PRO', fr: 'Formation professionnelle', ar: 'التكوين المهني' },
  { v: 'PRISE_EN_CHARGE_TOTALE', fr: 'Prise en charge totale dans un établissement spécialisé', ar: 'التكفل الكلي داخل مؤسسة متخصصة' },
  { v: 'BOURSE_ETUDES', fr: 'Attribution d’une bourse d’études', ar: 'تخصيص منحة دراسية' }, { v: 'SOUTIEN_EDUCATIF', fr: 'Soutien et accompagnement éducatifs', ar: 'الدعم والمواكبة التربوية' },
  { v: 'CITE_UNIVERSITAIRE', fr: 'Accès à la cité universitaire', ar: 'الاستفادة من الحي الجامعي' }, { v: 'FORMATION_COMPLEMENTAIRE', fr: 'Formation complémentaire', ar: 'تكوين إضافي' },
];
/** Needs offered for each situation (same lists as the server), in display order. */
export const BESOINS_PAR_SITUATION: Record<string, string[]> = {
  INACTIF: ['BOURSE_LOGEMENT', 'AIDE_MATERIELLE', 'SOUTIEN_PSY', 'ETAT_CIVIL', 'RSU', 'AMO', 'CIN', 'INSERTION_ECONOMIQUE', 'ACTIVITE_GENERATRICE', 'FORMATION_PRO', 'PRISE_EN_CHARGE_TOTALE'],
  SCOLARISE: ['BOURSE_LOGEMENT', 'BOURSE_ETUDES', 'AIDE_MATERIELLE', 'SOUTIEN_EDUCATIF', 'ETAT_CIVIL', 'CITE_UNIVERSITAIRE', 'RSU', 'SOUTIEN_PSY', 'AMO', 'CIN'],
  ACTIVITE_PRO: ['BOURSE_LOGEMENT', 'SOUTIEN_PSY', 'AIDE_MATERIELLE', 'RSU', 'FORMATION_COMPLEMENTAIRE', 'CIN', 'INSERTION_ECONOMIQUE'],
  FORMATION: ['BOURSE_LOGEMENT', 'SOUTIEN_PSY', 'AIDE_MATERIELLE', 'RSU', 'AMO', 'CIN'],
};
export const TYPES_ORPHELIN: Opt[] = [
  { v: 'PERE', fr: 'Orphelin de père', ar: 'يتيم(ة) الأب' }, { v: 'MERE', fr: 'Orphelin de mère', ar: 'يتيم(ة) الأم' }, { v: 'PARENTS', fr: 'Orphelin des deux parents', ar: 'يتيم(ة) الأبوين' },
];
export const NATURES_SOUTIEN: Opt[] = [{ v: 'MATERIEL', fr: 'Matérielle', ar: 'مادية' }, { v: 'NATURE', fr: 'En nature', ar: 'عينية' }];
export const optLabel = (lang: Lang, o: Opt) => (lang === 'ar' ? o.ar : o.fr);

/** Category codes whose beneficiaries carry a fiche (same list as the server). */
export const FICHE_CATEGORIES = ['enfants-difficiles', 'scolarisation', 'complexes'];
