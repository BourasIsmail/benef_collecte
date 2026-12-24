import { Me } from './api';
import { Lang } from './i18n';

export const pick = (lang: Lang, o: { nomFr?: string; nomAr?: string } | undefined) => (o ? (lang === 'ar' ? o.nomAr || o.nomFr : o.nomFr) ?? '' : '');
export const provinceName = (lang: Lang, p: { nomFr?: string; nomAr?: string }) => pick(lang, p);
export const meScope = (me: Me, lang: Lang, t: (k: string) => string) => {
  if (isAdmin(me)) return t('national');
  const prov = me.provinceNomFr ? (lang === 'ar' ? me.provinceNomAr || me.provinceNomFr : me.provinceNomFr) : '';
  const reg = me.regionNomFr ? (lang === 'ar' ? me.regionNomAr || me.regionNomFr : me.regionNomFr) : '';
  return isProvince(me) ? `${prov} · ${reg}` : reg;
};
/** National administrators (all, EPS or CAPE perimeter): manage associations and établissements. */
/** Creates, changes and deletes associations and établissements: the administrators and the CAPE provincial accounts (own province). */
export const manages = (me: Me) => isAdmin(me) || me.role === 'PROVINCE_CAPE' || me.role === 'PROVINCE_CAPE_EPS';
export const isAdmin = (me: Me) => me.role === 'ADMIN' || me.role === 'ADMIN_EPS' || me.role === 'ADMIN_CAPE';
export const isProvince = (me: Me) => me.role === 'PROVINCE' || me.role === 'PROVINCE_EPS' || me.role === 'PROVINCE_CAPE' || me.role === 'PROVINCE_CAPE_EPS';
/** Programmes and prestations are not shown to the CAPE accounts; the catalogue is managed by ADMIN and ADMIN_EPS. */
export const seesProgrammes = (_me: Me) => true;
export const manageCatalog = (me: Me) => me.role === 'ADMIN' || me.role === 'ADMIN_EPS' || me.role === 'ADMIN_CAPE';
export const canWrite = (me: Me) => me.role !== 'REGIONAL' && !(isProvince(me) && !me.entryOpen);
export const fmtDate = (iso?: string) => (iso ? iso.slice(0, 10).split('-').reverse().join('/') : '');
export const fmtDateTime = (iso?: string) => (iso ? `${fmtDate(iso)} ${iso.slice(11, 16)}` : '');
export const initials = (b: { nomFr: string; prenomFr: string }) => ((b.prenomFr[0] ?? '') + (b.nomFr.replace(/^(EL|AL) /, '')[0] ?? '')).toUpperCase();
export const todayIso = () => new Date().toISOString().slice(0, 10);

/** Same idea as the server: strip diacritics/tatweel, unify alef, ya and ta marbuta, lower case, collapse spaces. */
export const normText = (s: string) =>
  s.normalize('NFD').replace(/[\u0300-\u036f\u064B-\u0652\u0640]/g, '').replace(/[أإآ]/g, 'ا').replace(/ى/g, 'ي').replace(/ة/g, 'ه').toLowerCase().replace(/\s+/g, ' ').trim();
