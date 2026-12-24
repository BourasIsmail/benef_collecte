import { Lang } from './i18n';

/** Fiche of the CAPE category (centres d'accompagnement et de protection de l'enfance). */
export const CAPE_CODE = 'cape';

export interface FicheCape {
  alias: string; numeroDossier: string; typePiece: string; numeroPiece: string; nationalite: string; lieuNaissance: string; adresse: string;
  visitesADomicile: boolean | null; dateAccueil: string; dateSortie: string; motifSortie: string;
  situationDifficulte: string; situationScolaire: string; situationFamiliale: string; situationFamilialeAutre: string; temoignageFamille: string;
  descriptionPhysique: string; etatSantePsychique: string; etatComportement: string;
  situationProfessionnelle: string; sourceRevenu: string; couvertureSociale: string; revenuMensuel: string; description: string;
  nomPere: string; nomMere: string; nomTuteur: string; telephoneParent: string; adresseParent: string;
  situationDifficulteAutre: string; typeViolence: string; degreViolence: string; sourceViolence: string; lieuViolence: string; dateViolence: string;
  violenceRepetee: string; observationViolence: string; handicap: boolean | null; typeHandicap: string;
}

export const emptyCape: FicheCape = {
  alias: '', numeroDossier: '', typePiece: '', numeroPiece: '', nationalite: 'MAROCAINE', lieuNaissance: '', adresse: '',
  visitesADomicile: null, dateAccueil: '', dateSortie: '', motifSortie: '',
  situationDifficulte: '', situationScolaire: '', situationFamiliale: '', situationFamilialeAutre: '', temoignageFamille: '',
  descriptionPhysique: '', etatSantePsychique: '', etatComportement: '',
  situationProfessionnelle: '', sourceRevenu: '', couvertureSociale: '', revenuMensuel: '', description: '',
  nomPere: '', nomMere: '', nomTuteur: '', telephoneParent: '', adresseParent: '',
  situationDifficulteAutre: '', typeViolence: '', degreViolence: '', sourceViolence: '', lieuViolence: '', dateViolence: '', violenceRepetee: '', observationViolence: '', handicap: null, typeHandicap: '',
};

export const HANDICAPS: Opt[] = [
  { v: 'MOTEUR', fr: 'Handicap moteur', ar: 'إعاقة حركية' }, { v: 'AUDITIF', fr: 'Handicap auditif', ar: 'إعاقة سمعية' },
  { v: 'VISUEL', fr: 'Handicap visuel', ar: 'إعاقة بصرية' }, { v: 'INTELLECTUEL', fr: 'Handicap intellectuel', ar: 'إعاقة ذهنية' },
  { v: 'MULTIPLE', fr: 'Handicap multiple', ar: 'إعاقة متعددة' }, { v: 'AUTRE', fr: 'Autre', ar: 'أخرى' },
];

export function toFormCape(f?: Record<string, unknown> | null): FicheCape {
  const o: Record<string, unknown> = { ...emptyCape };
  if (f) for (const k of Object.keys(emptyCape)) { const v = f[k]; if (v !== null && v !== undefined) o[k] = v; }
  // legacy free-text values
  const nat = String(o.nationalite ?? '');
  if (nat && nat !== 'MAROCAINE' && nat !== 'ETRANGERE') o.nationalite = /^maroc/i.test(nat.normalize('NFD').replace(/[̀-ͯ]/g, '').trim()) || nat.includes('مغرب') ? 'MAROCAINE' : 'ETRANGERE';
  if (o.couvertureSociale === 'RAMED') o.couvertureSociale = 'AMO_TADAMON';
  return o as unknown as FicheCape;
}
export function capeBody(f: FicheCape) {
  const o: Record<string, unknown> = {};
  for (const [k, v] of Object.entries(f)) o[k] = v === '' ? null : v;
  return o;
}

export type Opt = { v: string; fr: string; ar: string };
export const TYPES_PIECE: Opt[] = [
  { v: 'SANS', fr: 'Sans', ar: 'بدون' }, { v: 'CIN', fr: 'CIN', ar: 'البطاقة الوطنية' }, { v: 'PASSEPORT', fr: 'Passeport', ar: 'جواز السفر' }, { v: 'ACTE_NAISSANCE', fr: 'Acte de naissance', ar: 'عقد الازدياد' },
];
export const DIFFICULTES: Opt[] = [
  { v: 'RUE', fr: 'Enfant en situation de rue', ar: 'طفل في وضعية الشارع' }, { v: 'HANDICAP', fr: 'Enfant en situation de handicap', ar: 'طفل في وضعية إعاقة' },
  { v: 'CONFLIT_LOI', fr: 'Enfant en conflit avec la loi', ar: 'طفل في نزاع مع القانون' }, { v: 'VIOLENCE', fr: 'Enfant victime de violence', ar: 'طفل ضحية عنف' },
  { v: 'ABANDON', fr: 'Enfant abandonné', ar: 'طفل مهمل' }, { v: 'TRAVAIL', fr: 'Enfant en situation de travail', ar: 'طفل في وضعية شغل' },
  { v: 'FEMME_VIOLENCE', fr: 'Femme en situation de violence', ar: 'امرأة في وضعية عنف' }, { v: 'AGEE', fr: 'Personne âgée', ar: 'شخص مسن' },
  { v: 'NON_ENREGISTRE', fr: 'Non enregistré à l’état civil', ar: 'غير مسجل في الحالة المدنية' }, { v: 'MENDICITE', fr: 'Situation de mendicité', ar: 'وضعية تسول' },
  { v: 'MIGRATION', fr: 'Situation de migration', ar: 'وضعية هجرة' }, { v: 'ADDICTION', fr: 'Cas d’addiction', ar: 'حالة إدمان' }, { v: 'AUTRE', fr: 'Autre (à préciser)', ar: 'أخرى (يرجى التحديد)' },
];
export const SCOLAIRES: Opt[] = [
  { v: 'SCOLARISE', fr: 'Scolarisé', ar: 'متمدرس' }, { v: 'DESCOLARISE', fr: 'Déscolarisé', ar: 'منقطع عن الدراسة' }, { v: 'ANALPHABETE', fr: 'Analphabète', ar: 'أمي' },
  { v: 'ALPHABETISATION', fr: 'Alphabétisation', ar: 'محو الأمية' }, { v: 'ECOLE_CORANIQUE', fr: 'École coranique', ar: 'الكُتّاب القرآني' }, { v: 'FORMATION_PRO', fr: 'Formation professionnelle', ar: 'التكوين المهني' },
  { v: 'NON_SCOLARISE', fr: 'Non scolarisé', ar: 'غير متمدرس' }, { v: 'EDUCATION_NON_FORMELLE', fr: 'Éducation non formelle', ar: 'التربية غير النظامية' },
  { v: 'EN_FORMATION_PRO', fr: 'En formation professionnelle', ar: 'في طور التكوين المهني' }, { v: 'DECROCHAGE', fr: 'Décrochage scolaire', ar: 'الهدر المدرسي' },
];
export const FAMILIALES: Opt[] = [
  { v: 'CELIBATAIRE', fr: 'Célibataire', ar: 'أعزب(ة)' }, { v: 'MARIE', fr: 'Marié(e)', ar: 'متزوج(ة)' }, { v: 'DIVORCE', fr: 'Divorcé(e)', ar: 'مطلق(ة)' },
  { v: 'VEUF', fr: 'Veuf / veuve', ar: 'أرمل(ة)' }, { v: 'AUTRE', fr: 'Autre situation (à préciser)', ar: 'وضعية أخرى (يرجى التحديد)' },
];
export const PSYCHIQUES: Opt[] = [{ v: 'SANS_TROUBLES', fr: 'Sans troubles psychiques', ar: 'بدون اضطرابات نفسية' }, { v: 'AVEC_TROUBLES', fr: 'Avec troubles psychiques', ar: 'مع اضطرابات نفسية' }];
export const COMPORTEMENTS: Opt[] = [
  { v: 'AGITATION', fr: 'Agitation motrice', ar: 'فرط الحركة' }, { v: 'IMPULSIVITE', fr: 'Impulsivité', ar: 'الاندفاعية' }, { v: 'AGRESSIVITE', fr: 'Agressivité', ar: 'العدوانية' },
  { v: 'DESOBEISSANCE', fr: 'Désobéissance', ar: 'العصيان' }, { v: 'INSTABILITE', fr: 'Instabilité émotionnelle', ar: 'عدم الاستقرار العاطفي' },
];
export const PROFESSIONNELLES: Opt[] = [
  { v: 'ELEVE', fr: 'Élève', ar: 'تلميذ(ة)' }, { v: 'ETUDIANT', fr: 'Étudiant(e)', ar: 'طالب(ة)' }, { v: 'FEMME_FOYER', fr: 'Femme au foyer', ar: 'ربة بيت' },
  { v: 'JOURNALIER', fr: 'Journalier', ar: 'عامل(ة) يومي(ة)' }, { v: 'SANS', fr: 'Sans', ar: 'بدون عمل' }, { v: 'SALARIE_PRIVE', fr: 'Salarié du privé', ar: 'أجير(ة) بالقطاع الخاص' },
  { v: 'SALARIE_PUBLIC', fr: 'Salarié du public', ar: 'موظف(ة) بالقطاع العمومي' }, { v: 'RETRAITE', fr: 'Retraité(e)', ar: 'متقاعد(ة)' },
];
export const COUVERTURES: Opt[] = [
  { v: 'AMO_TADAMON', fr: 'AMO Tadamon', ar: 'AMO تضامن' }, { v: 'SANS', fr: 'Sans couverture', ar: 'بدون تغطية' }, { v: 'AMO_CNSS', fr: 'AMO CNSS', ar: 'AMO الصندوق الوطني للضمان الاجتماعي' },
  { v: 'AMO_CNOPS', fr: 'AMO CNOPS', ar: 'AMO الصندوق الوطني لمنظمات الاحتياط الاجتماعي' }, { v: 'ASSURANCE_PRIVEE', fr: 'Assurance privée', ar: 'تأمين خاص' }, { v: 'MUTUELLE', fr: 'Mutuelle', ar: 'تعاضدية' },
];
export const NATIONALITES: Opt[] = [{ v: 'MAROCAINE', fr: 'Marocaine', ar: 'مغربية' }, { v: 'ETRANGERE', fr: 'Étrangère', ar: 'أجنبية' }];
export const OUI_NON: Opt[] = [{ v: 'OUI', fr: 'Oui', ar: 'نعم' }, { v: 'NON', fr: 'Non', ar: 'لا' }];
export const REVENUS: Opt[] = [
  { v: 'MOINS_500', fr: 'Moins de 500', ar: 'أقل من 500' }, { v: '500_1000', fr: '500 < revenu < 1000', ar: 'بين 500 و 1000' }, { v: '1000_1500', fr: '1000 < revenu < 1500', ar: 'بين 1000 و 1500' },
  { v: '1500_2000', fr: '1500 < revenu < 2000', ar: 'بين 1500 و 2000' }, { v: 'PLUS_2000', fr: 'Plus de 2000', ar: 'أكثر من 2000' },
];
export const capeLabel = (lang: Lang, o: Opt) => (lang === 'ar' ? o.ar : o.fr);
