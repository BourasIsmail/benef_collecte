'use client';
import { FormEvent, useEffect, useMemo, useRef, useState } from 'react';
import { useRouter } from 'next/navigation';
import { api, ApiError, Beneficiary, CheckResult, Etablissement, Match, RefData } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { useI18n } from '@/lib/i18n';
import { Icon } from '@/lib/icons';
import { useToast } from '@/lib/toast';
import { fmtDate, pick, todayIso } from '@/lib/util';
import { SearchSelect } from './SearchSelect';
import { FicheSection } from './FicheSection';
import { FicheCapeSection } from './FicheCapeSection';
import { CAPE_CODE, capeBody, emptyCape, FicheCape, toFormCape } from '@/lib/ficheCape';
import { HANDICAP_BENEF } from '@/lib/handicap';
import { emptyFiche, Fiche, FICHE_CATEGORIES, toBody, toFormFiche } from '@/lib/fiche';

interface Form {
  associationId: string; etablissementId: string; nomFr: string; prenomFr: string; nomAr: string; prenomAr: string;
  dateNaissance: string; sexe: '' | 'F' | 'M'; cin: string; handicap: '' | 'yes' | 'no'; handicapType: string;
}
const empty: Form = { associationId: '', etablissementId: '', nomFr: '', prenomFr: '', nomAr: '', prenomAr: '', dateNaissance: '', sexe: '', cin: '', handicap: '', handicapType: '' };

/** Red star = required field. Decorative: the inputs carry the real `required` attribute. */
function Req() { return <span className="req" aria-hidden="true">*</span>; }

export function BeneficiaryForm({ existing }: { existing?: Beneficiary }) {
  const { t, lang, err } = useI18n();
  const { me } = useAuth();
  // provincial CAPE account: the association is always « Entraide Nationale » (technical one) and cannot be changed
  const capeLocked = me?.role === 'PROVINCE_CAPE';
  const toast = useToast();
  const router = useRouter();
  const [ref, setRef] = useState<RefData | null>(null);
  const [etabs, setEtabs] = useState<Etablissement[]>([]);
  const [f, setF] = useState<Form>(existing ? {
    associationId: String(existing.associationId), etablissementId: String(existing.etablissementId), nomFr: existing.nomFr, prenomFr: existing.prenomFr,
    nomAr: existing.nomAr, prenomAr: existing.prenomAr, dateNaissance: existing.dateNaissance, sexe: existing.sexe, cin: existing.cin ?? '',
    handicap: existing.handicap == null ? '' : existing.handicap ? 'yes' : 'no', handicapType: existing.handicapType ?? '',
  } : empty);
  const [check, setCheck] = useState<CheckResult | null>(null);
  const [checking, setChecking] = useState(false);
  const [confirm, setConfirm] = useState(false);
  const [error, setError] = useState('');
  const [fields, setFields] = useState<Record<string, string>>({});
  const [busy, setBusy] = useState(false);
  const [fiche, setFiche] = useState<Fiche>(emptyFiche);
  const [cape, setCape] = useState<FicheCape>(emptyCape);
  const [ficheErr, setFicheErr] = useState<Record<string, string>>({});
  const seq = useRef(0);

  useEffect(() => { if (existing) { setFiche(toFormFiche(existing.fiche as never)); if (existing.ficheCape) setCape(toFormCape(existing.ficheCape)); } }, [existing]);
  useEffect(() => { api<RefData>('/ref').then(setRef); api<Etablissement[]>('/etablissements').then((l) => setEtabs(capeLocked ? l.filter((e) => e.associationSysteme) : l)); }, [capeLocked]);
  useEffect(() => {
    if (!capeLocked || existing || f.associationId || !etabs.length) return;
    chooseAssociation(String(etabs[0].associationId));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [capeLocked, etabs]);

  // association filter first, then the établissement of that association
  const assocOptions = useMemo(() => {
    const m = new Map<number, { name: string; prov: string }>();
    for (const e of etabs) m.set(e.associationId, { name: e.associationNom, prov: pick(lang, { nomFr: e.provinceNomFr, nomAr: e.provinceNomAr }) });
    return [...m.entries()].sort((a, b) => a[1].name.localeCompare(b[1].name, 'ar')).map(([id, v]) => ({ value: String(id), label: v.name, hint: v.prov }));
  }, [etabs, lang]);
  const etabOfAssoc = useMemo(() => etabs.filter((e) => String(e.associationId) === f.associationId), [etabs, f.associationId]);
  const selectedEtab = etabs.find((e) => String(e.id) === f.etablissementId);

  function chooseAssociation(id: string) {
    const list = etabs.filter((e) => String(e.associationId) === id);
    setF((c) => ({ ...c, associationId: id, etablissementId: list.length === 1 ? String(list[0].id) : '' }));
  }

  const ready = f.nomFr.trim() && f.prenomFr.trim() && f.dateNaissance.length === 10;
  useEffect(() => {
    setConfirm(false);
    if (!ready) { setCheck(null); return; }
    const my = ++seq.current;
    setChecking(true);
    const h = setTimeout(() => {
      api<CheckResult>('/beneficiaries/check', { method: 'POST', body: { nomFr: f.nomFr, prenomFr: f.prenomFr, dateNaissance: f.dateNaissance, excludeId: existing?.id } })
        .then((r) => { if (my === seq.current) setCheck(r); })
        .catch(() => { if (my === seq.current) setCheck(null); })
        .finally(() => { if (my === seq.current) setChecking(false); });
    }, 350);
    return () => clearTimeout(h);
  }, [f.nomFr, f.prenomFr, f.dateNaissance, ready, existing?.id]);

  const set = (k: keyof Form) => (e: { target: { value: string } }) => setF((c) => ({ ...c, [k]: e.target.value } as Form));
  const blocked = !!check && check.exact.length > 0 && !confirm;
  const complete = f.associationId && f.etablissementId && f.nomFr.trim() && f.prenomFr.trim() && f.nomAr.trim() && f.prenomAr.trim() && f.dateNaissance && f.sexe && f.handicap && (f.handicap === 'no' || f.handicapType);
  const catName = useMemo(() => { const c = selectedEtab && ref ? ref.categories.find((x) => x.id === selectedEtab.categoryId) : undefined; return c ? pick(lang, c) : ''; }, [selectedEtab, ref, lang]);

  const catCode = useMemo(() => (selectedEtab && ref ? ref.categories.find((x) => x.id === selectedEtab.categoryId)?.code : undefined), [selectedEtab, ref]);
  const isCape = catCode === CAPE_CODE;
  const needsFiche = !isCape && ((!!catCode && FICHE_CATEGORIES.includes(catCode)) || !!selectedEtab?.ficheDetaillee);

  async function submit(e: FormEvent) {
    e.preventDefault();
    setError(''); setFields({}); setFicheErr({}); setBusy(true);
    const { associationId: _a, handicap: _h, handicapType: _ht, ...rest } = f;
    const body = { ...rest, handicap: f.handicap === 'yes', handicapType: f.handicap === 'yes' ? f.handicapType : null, etablissementId: Number(f.etablissementId), cin: (isCape && cape.typePiece !== 'CIN') ? null : (f.cin.trim() || null), confirmDuplicate: confirm, fiche: needsFiche ? toBody(fiche) : null, ficheCape: isCape ? capeBody(cape) : null };
    try {
      let created: { id: number; categoryCode?: string; suiviAvailable?: boolean } | null = null;
      if (existing) await api('/beneficiaries/' + existing.id, { method: 'PUT', body }); else created = await api('/beneficiaries', { method: 'POST', body });
      toast(t('saved'));
      // new beneficiary: go straight to the follow-up page when one exists for the category
      router.push(created && (created.categoryCode === CAPE_CODE || created.suiviAvailable) ? `/beneficiaries/${created.id}/suivi` : '/beneficiaries');
    } catch (ex) {
      if (ex instanceof ApiError) {
        if (ex.code === 'DUPLICATE') setCheck(ex.data);
        else if (ex.code === 'FICHE_INVALID') { setFicheErr(ex.data ?? {}); setError(err(ex.code)); }
        else if (ex.code === 'VALIDATION') { setFields(ex.data ?? {}); setError(err(ex.code)); }
        else setError(err(ex.code));
      } else setError(err('INTERNAL'));
    } finally { setBusy(false); }
  }

  const matchCard = (m: Match, k: number) => (
    <div className="m" key={k}>
      {m.nomFr ? <><b>{m.nomFr} {m.prenomFr}</b><span>{fmtDate(m.dateNaissance)}{m.visible && <> · <span className="ar">{m.etablissementNom}</span> · <span className="ar">{m.associationNom}</span> · {pick(lang, { nomFr: m.provinceNomFr, nomAr: m.provinceNomAr })}</>}</span></> : null}
      {!m.visible && <span>{t('dupHidden')}</span>}
    </div>
  );

  return (
    <form className="form" onSubmit={submit}>
      <div className="card">
        <div className="fields">
          <div className="sect"><Icon name="asso" size={16} />{t('secAssociation')}</div>
          <label className="span2"><span>{capeLocked ? t('fAssociationCape') : t('fAssociation')}<Req /></span>
            {capeLocked
              ? <input id="association" type="text" dir="rtl" readOnly value={assocOptions[0]?.label ?? ''} />
              : <SearchSelect id="association" options={assocOptions} value={f.associationId} onChange={chooseAssociation} placeholder={t('chooseAssociation')} required />}
          </label>
          <label className="span2"><span>{t('fEtablissement')}<Req /></span>
            <select id="etablissement" required value={f.etablissementId} onChange={set('etablissementId')} disabled={!f.associationId}>
              <option value="">{f.associationId ? t('chooseEtablissement') : t('pickAssocFirst')}</option>
              {etabOfAssoc.map((e) => <option key={e.id} value={e.id}>{e.nomAr}</option>)}
            </select>
            {f.associationId && etabOfAssoc.length === 0 && <span className="fielderr">{t('noEtab')}</span>}
            {catName && <span className="cats" style={{ marginTop: 4 }}><span className="pill cat">{catName}</span></span>}
          </label>
          <div className="sect"><Icon name="user" size={16} />{t('secIdentity')}</div>
          <label><span>{t('fNomFr')}<Req /></span><input id="nomFr" type="text" required maxLength={120} value={f.nomFr} onChange={set('nomFr')} autoComplete="off" />{fields.nomFr && <span className="fielderr">{fields.nomFr}</span>}</label>
          <label><span>{t('fPrenomFr')}<Req /></span><input id="prenomFr" type="text" required maxLength={120} value={f.prenomFr} onChange={set('prenomFr')} autoComplete="off" /></label>
          <label><span>{t('fNomAr')}<Req /></span><input id="nomAr" type="text" dir="rtl" required maxLength={120} value={f.nomAr} onChange={set('nomAr')} autoComplete="off" /></label>
          <label><span>{t('fPrenomAr')}<Req /></span><input id="prenomAr" type="text" dir="rtl" required maxLength={120} value={f.prenomAr} onChange={set('prenomAr')} autoComplete="off" /></label>
          <label><span>{t('fDob')}<Req /></span><input id="dob" type="date" required min="1900-01-01" max={todayIso()} value={f.dateNaissance} onChange={set('dateNaissance')} />{fields.dateNaissance && <span className="fielderr">{fields.dateNaissance}</span>}</label>
          <label><span>{t('fSex')}<Req /></span>
            <div className="seg" role="radiogroup" aria-required="true">
              <label><input type="radio" name="sexe" value="F" checked={f.sexe === 'F'} onChange={set('sexe')} />{t('F')}</label>
              <label><input type="radio" name="sexe" value="M" checked={f.sexe === 'M'} onChange={set('sexe')} />{t('M')}</label>
            </div>
          </label>
          <label><span>{t('fHandicap')}<Req /></span>
            <div className="seg" role="radiogroup" aria-required="true">
              <label><input type="radio" name="handicap" value="yes" checked={f.handicap === 'yes'} onChange={set('handicap')} />{t('yes')}</label>
              <label><input type="radio" name="handicap" value="no" checked={f.handicap === 'no'} onChange={(e) => setF((c) => ({ ...c, handicap: 'no', handicapType: '' }))} />{t('no')}</label>
            </div>
          </label>
          {f.handicap === 'yes' && (
            <label><span>{t('fHandicapType')}<Req /></span>
              <select id="handicapType" required value={f.handicapType} onChange={set('handicapType')}>
                <option value="">{t('fi_choose')}</option>
                {HANDICAP_BENEF.map((o) => <option key={o.v} value={o.v}>{lang === 'ar' ? o.ar : o.fr}</option>)}
              </select>{fields.handicapType && <span className="fielderr">{t('fi_choose')}</span>}</label>
          )}
          {!isCape && <div className="sect"><Icon name="bolt" size={16} />{t('secMore')}</div>}
          {!isCape && <label>{t('fCin')}<input id="cin" type="text" maxLength={20} value={f.cin} onChange={set('cin')} autoComplete="off" dir="ltr" /></label>}
        </div>
        {needsFiche && <div style={{ marginTop: 18 }}><FicheSection value={fiche} onChange={setFiche} errors={ficheErr} /></div>}
        {isCape && <div style={{ marginTop: 18 }}><FicheCapeSection value={cape} onChange={setCape} errors={ficheErr} cin={f.cin} onCin={(v) => setF((c) => ({ ...c, cin: v }))} /></div>}
        {error && <div className="alert bad" style={{ marginTop: 14 }} role="alert">{error}</div>}
        <div className="actions">
          <button className="btn primary" id="save" type="submit" disabled={busy || blocked || !complete}><Icon name="check" size={16} />{t('save')}</button>
          <button className="btn" type="button" onClick={() => router.push('/beneficiaries')}>{t('cancel')}</button>
        </div>
      </div>
      <div className="card" aria-live="polite">
        <div className="head"><h2>{t('dupTitle')}</h2></div>
        {!ready && <div className="idle"><span className="chip"><Icon name="dup" size={26} /></span><span>{t('dupIdle')}</span></div>}
        {ready && !check && checking && <div className="idle"><span>{t('dupChecking')}</span></div>}
        {ready && check && (
          <>
            {check.exact.length > 0 ? (
              <div className="chk bad">
                <div className="hd"><Icon name="alert" size={24} />{t('dupExact')}</div>
                {check.exact.map(matchCard)}
                <label className="cb"><input id="confirmDup" type="checkbox" checked={confirm} onChange={(e) => setConfirm(e.target.checked)} /><span>{t('dupConfirm')}</span></label>
              </div>
            ) : <div className="chk ok"><div className="hd"><Icon name="check" size={24} />{t('dupOk')}</div></div>}
            {check.similar.length > 0 && (
              <div className="chk warn" style={{ marginTop: 12 }}>
                <div className="hd"><Icon name="alert" size={22} />{t('dupSimilar')}</div>
                {check.similar.map((s, k) => <div key={k}>{matchCard(s.match, k)}<span style={{ fontSize: 12.5 }}>→ {t(s.reason)}</span></div>)}
              </div>
            )}
            <div className="keyline hint" style={{ marginTop: 12 }}>{t('dupKey')} : <code>{check.key}</code></div>
          </>
        )}
      </div>
    </form>
  );
}
