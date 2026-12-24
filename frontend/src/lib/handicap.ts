export interface HandicapOpt { v: string; fr: string; ar: string }
/** Type de handicap du bénéficiaire (même liste que le dossier médical du suivi). */
export const HANDICAP_BENEF: HandicapOpt[] = [
  { v: 'MOTEUR', fr: 'Handicap moteur', ar: 'إعاقة حركية' }, { v: 'AUDITIF', fr: 'Handicap auditif', ar: 'إعاقة سمعية' },
  { v: 'VISUEL', fr: 'Handicap visuel', ar: 'إعاقة بصرية' }, { v: 'INTELLECTUEL', fr: 'Handicap intellectuel', ar: 'إعاقة ذهنية' },
  { v: 'MULTIPLE', fr: 'Handicap multiple', ar: 'إعاقة متعددة' }, { v: 'AUTRE', fr: 'Autre', ar: 'أخرى' },
];
