/** Follow-up sub-folders of CAPE beneficiaries (same keys as the server's SuiviType). */
export type SuiviKind = 'MEDICAL' | 'SOCIAL' | 'JUDICIAIRE' | 'SCOLAIRE' | 'ACCOMPAGNEMENT' | 'BESOIN' | 'PRESTATION' | 'ORIENTATION';
export interface SuiviField { key: string; fr: string; ar: string; kind: 'text' | 'long' | 'date' | 'email' | 'select'; options?: SuiviOpt[]; arKey?: string; display?: boolean; showIf?: (d: Record<string, string>) => boolean; required?: boolean }
export interface PrestationOption { id: number; nomFr: string; nomAr?: string }
export interface ProgrammeOption { id: number; nomFr: string; nomAr?: string; prestations: PrestationOption[] }
export interface EtabOption { id: number; nomAr: string; nomFr?: string; associationNom: string; programmes: ProgrammeOption[] }
export interface SuiviOpt { v: string; fr: string; ar: string }
export interface SuiviDef { kind: SuiviKind; fr: string; ar: string; files: boolean; fields: SuiviField[] }

const f = (key: string, fr: string, ar: string, kind: SuiviField['kind'] = 'text', options?: SuiviOpt[]): SuiviField => ({ key, fr, ar, kind, options });
const o = (v: string, fr: string, ar: string): SuiviOpt => ({ v, fr, ar });
const YN = [o('OUI', 'Oui', 'نعم'), o('NON', 'Non', 'لا')];

export const SUIVI: SuiviDef[] = [
  { kind: 'MEDICAL', fr: 'Dossier médical', ar: 'الملف الطبي', files: true, fields: [
    f('situationMedicale', 'Situation médicale', 'الوضعية الطبية', 'select', [o('PHYSIQUE', 'Physique', 'جسدية'), o('PSYCHIQUE', 'Psychique', 'نفسية'), o('CHRONIQUE', 'Chronique', 'مزمنة'), o('HANDICAP', 'Handicap', 'إعاقة')]),
    { ...f('typeHandicap', 'Type de handicap', 'نوع الإعاقة', 'select', [o('MOTEUR', 'Handicap moteur', 'إعاقة حركية'), o('AUDITIF', 'Handicap auditif', 'إعاقة سمعية'), o('VISUEL', 'Handicap visuel', 'إعاقة بصرية'), o('INTELLECTUEL', 'Handicap intellectuel', 'إعاقة ذهنية'), o('MULTIPLE', 'Handicap multiple', 'إعاقة متعددة'), o('AUTRE', 'Autre', 'أخرى')]), showIf: (d) => d.situationMedicale === 'HANDICAP', required: true }, f('date', 'Date', 'التاريخ', 'date'), f('medecin', 'Médecin', 'الطبيب'),
    f('utilisationMedicament', 'Utilisation de médicaments', 'استعمال الأدوية', 'select', YN), f('historiqueMedicale', 'Historique médical', 'السوابق الطبية', 'long'), f('observation', 'Observation', 'ملاحظة', 'long') ] },
  { kind: 'SOCIAL', fr: 'Social (violence)', ar: 'اجتماعي (عنف)', files: false, fields: [
    f('situationDifficulte', 'Situation de difficulté', 'وضعية الصعوبة', 'select', [o('VIOLENCE', 'Victime de violence', 'ضحية عنف'), o('ABANDON', 'Abandon', 'تخلي'), o('NEGLIGENCE', 'Négligence', 'إهمال'), o('EXPLOITATION', 'Exploitation', 'استغلال')]), f('typeViolence', 'Type de violence', 'نوع العنف'), f('degre', 'Degré', 'الدرجة'),
    f('sourceViolence', 'Source de la violence', 'مصدر العنف'), f('lieuViolence', 'Lieu de la violence', 'مكان العنف'), f('dateViolence', 'Date de la violence', 'تاريخ العنف', 'date'),
    f('violenceRepetee', 'Violence répétée', 'تكرار العنف'), f('observation', 'Observation', 'ملاحظة', 'long') ] },
  { kind: 'JUDICIAIRE', fr: 'Dossier judiciaire', ar: 'الملف القضائي', files: true, fields: [
    f('peine', 'Peine', 'العقوبة', 'select', [o('CRIMINELLES', 'Peines criminelles', 'عقوبات جنائية'), o('CORRECTIONNELLES', 'Peines correctionnelles', 'عقوبات جنحية'), o('DE_POLICE', 'Peines de police', 'عقوبات ضبطية')]), f('peinesCriminelles', 'Peines criminelles', 'العقوبات الجنائية', 'select', [o('PEINE_DE_MORT', 'Peine de mort', 'الإعدام'), o('RECLUSION', 'Réclusion', 'السجن المؤبد أو المؤقت'), o('DETENTION_CRIMINELLE', 'Détention criminelle', 'الاعتقال الجنائي')]), f('duree', 'Durée', 'المدة'), f('lieux', 'Lieux', 'الأماكن'),
    f('date', 'Date', 'التاريخ', 'date'), f('description', 'Description', 'الوصف', 'long') ] },
  { kind: 'SCOLAIRE', fr: 'Scolaire', ar: 'دراسي', files: true, fields: [
    f('type', 'Type', 'النوع', 'select', [o('MEDICALE', 'Médicale', 'طبي'), o('SCOLAIRE', 'Scolaire', 'دراسي'), o('JUDICIAIRE', 'Judiciaire', 'قضائي'), o('SOCIAL', 'Social', 'اجتماعي')]), f('date', 'Date', 'التاريخ', 'date'), f('decisions', 'Décisions', 'القرارات', 'long') ] },
  { kind: 'ACCOMPAGNEMENT', fr: 'Contact', ar: 'جهة الاتصال', files: false, fields: [
    f('preciserAccompagnement', 'Préciser l’accompagnement', 'تحديد المواكبة'), f('nomAccompagnement', 'Nom', 'الاسم'), f('prenomAccompagnement', 'Prénom', 'النسب'),
    f('adresseAccompagnement', 'Adresse', 'العنوان'), f('telephoneAccompagnement', 'Téléphone', 'الهاتف'), f('emailAccompagnement', 'E-mail', 'البريد الإلكتروني', 'email') ] },
  { kind: 'PRESTATION', fr: 'Prestations', ar: 'الخدمات', files: true, fields: [
    { ...f('etablissementNomFr', 'Établissement', 'المؤسسة'), arKey: 'etablissementNom', display: true }, { ...f('programmeNomFr', 'Programme', 'البرنامج'), arKey: 'programmeNomAr', display: true }, { ...f('prestationNomFr', 'Prestation', 'الخدمة'), arKey: 'prestationNomAr', display: true },
    f('orientation', 'Orientation', 'التوجيه', 'select', [o('INTERNE', 'Service interne', 'مصلحة داخلية'), o('EXTERNE', 'Service externe', 'مصلحة خارجية')]), f('serviceInterne', 'Service', 'المصلحة'), f('dateDebut', 'Date de la prestation', 'تاريخ الخدمة', 'date'),
    f('statut', 'Statut prestation', 'حالة الخدمة'), f('description', 'Description', 'الوصف', 'long') ] },
  { kind: 'ORIENTATION', fr: 'Orientation', ar: 'التوجيه', files: true, fields: [
    f('orientation', 'Orientation', 'نوع التوجيه', 'select', [o('INTERNE', 'Interne (établissement de la province)', 'داخلي (مؤسسة بالإقليم)'), o('EXTERNE', 'Externe', 'خارجي')]),
    { ...f('structureExterne', 'Structure d’orientation', 'الجهة الموجه إليها'), showIf: (d) => d.orientation === 'EXTERNE', required: true },
    { ...f('etablissementNomFr', 'Établissement d’accueil', 'المؤسسة المستقبِلة'), arKey: 'etablissementNom', display: true },
    f('dateOrientation', 'Date d’orientation', 'تاريخ التوجيه', 'date'), f('motif', 'Motif', 'السبب', 'long'),
    { ...f('statutOrientation', 'Réponse de l’établissement', 'جواب المؤسسة', 'select', [o('EN_ATTENTE', 'En attente de réponse', 'في انتظار الجواب'), o('REJOINT', 'A rejoint l’établissement', 'التحق بالمؤسسة'), o('NON_REJOINT', 'N’a pas rejoint', 'لم يلتحق')]), display: true },
    { ...f('dateDecision', 'Date de la réponse', 'تاريخ الجواب', 'date'), display: true } ] },
];

/** Tabs of the follow-up page, in order (Social/Scolaire/Besoins entries are kept in the database but no longer offered). */
export const MENU: SuiviKind[] = ['PRESTATION', 'ORIENTATION', 'MEDICAL', 'JUDICIAIRE', 'ACCOMPAGNEMENT'];

export interface SuiviFile { id: number; name: string; contentType: string; size: number; createdAt: string }
export interface SuiviEntry {
  id: number; type: SuiviKind; entryDate?: string; data: Record<string, string>; files: SuiviFile[];
  createdAt: string; createdBy?: string; updatedAt: string; updatedBy?: string;
}

export const MAX_FILE_BYTES = 10 * 1024 * 1024;
export const MAX_FILES_PER_ENTRY = 5;
export const ALLOWED_FILE_TYPES = ['application/pdf', 'image/jpeg', 'image/png'];
export const fmtSize = (n: number) => (n < 1024 * 1024 ? `${Math.max(1, Math.round(n / 1024))} Ko` : `${(n / 1024 / 1024).toFixed(1)} Mo`);
