'use client';
import { FormEvent, useCallback, useEffect, useMemo, useState } from 'react';
import { api, ApiError, Etablissement, Personnel, Programme, RefData, SrhPerson, SrhProvince } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { useI18n } from '@/lib/i18n';
import { Icon } from '@/lib/icons';
import { Modal } from '@/components/Modal';
import { Pager } from '@/components/Pager';
import { SearchSelect } from '@/components/SearchSelect';
import { usePaged } from '@/lib/paging';
import { useToast } from '@/lib/toast';
import { DIPLOMES, NIVEAUX, normName, PERSONNEL_TYPES, SITUATIONS, STATUTS } from '@/lib/personnel';
import { canWrite, fmtDate, isAdmin, isProvince, pick, seesProgrammes } from '@/lib/util';

type Dlg = { kind: 'form'; p: Personnel | null } | { kind: 'import' } | { kind: 'delete'; p: Personnel } | null;

/** Personnel of the établissements: agents of the Entraide Nationale (imported from SUIVI RH) and external staff. */
export default function PersonnelPage() {
  const { me } = useAuth();
  const { t, lang, err } = useI18n();
  const toast = useToast();
  const [ref, setRef] = useState<RefData | null>(null);
  const [list, setList] = useState<Personnel[] | null>(null);
  const [q, setQ] = useState('');
  const [prov, setProv] = useState('');
  const [type, setType] = useState('');
  const [cat, setCat] = useState('');
  const [dlg, setDlg] = useState<Dlg>(null);
  const [error, setError] = useState('');

  const load = useCallback(() => {
    const p = new URLSearchParams();
    if (q.trim()) p.set('q', q.trim());
    if (prov) p.set('provinceId', prov);
    if (type) p.set('type', type);
    if (cat) p.set('categorie', cat);
    api<Personnel[]>('/personnel?' + p).then(setList).catch((e) => setError(err(e instanceof ApiError ? e.code : 'INTERNAL')));
  }, [q, prov, type, cat, err]);
  const pg = usePaged(list, [q, prov, type, cat].join('|'));
  useEffect(() => { api<RefData>('/ref').then(setRef); }, []);
  useEffect(() => { const h = setTimeout(load, 200); return () => clearTimeout(h); }, [load]);

  if (!me || !ref) return <div className="center"><div className="spinner" /></div>;
  const write = canWrite(me);

  return (
    <>
      <div className="top">
        <div><h1>{t('pl_title')}</h1><p className="sub">{t('pl_sub')}</p></div>
        {write && <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          {(isAdmin(me) || isProvince(me)) && <button className="btn" type="button" onClick={() => setDlg({ kind: 'import' })}><Icon name="user" size={16} />{t('pl_import')}</button>}
          <button className="btn primary" type="button" onClick={() => setDlg({ kind: 'form', p: null })}><Icon name="form" size={16} />{t('pl_add')}</button>
        </div>}
      </div>
      <div className="card">
        <div className="filters">
          <div className="field"><Icon name="search" /><input type="text" placeholder={t('pl_search')} value={q} onChange={(e) => setQ(e.target.value)} aria-label={t('pl_search')} dir="auto" /></div>
          {ref.provinces.length > 1 && (
            <select value={prov} onChange={(e) => setProv(e.target.value)} aria-label={t('allProvinces')}>
              <option value="">{t('allProvinces')}</option>
              {ref.provinces.map((p) => <option key={p.id} value={p.id}>{pick(lang, p)}</option>)}
            </select>
          )}
          <select value={type} onChange={(e) => setType(e.target.value)} aria-label={t('pl_allTypes')}>
            <option value="">{t('pl_allTypes')}</option>
            {PERSONNEL_TYPES.map((k) => <option key={k} value={k}>{t('pl_type_' + k)}</option>)}
          </select>
          <select value={cat} onChange={(e) => setCat(e.target.value)} aria-label={t('pl_allCats')}>
            <option value="">{t('pl_allCats')}</option>
            {['ENTRAIDE', 'EXTERNE'].map((k) => <option key={k} value={k}>{t('pl_cat_' + k)}</option>)}
          </select>
        </div>
        {error && <div className="alert bad" style={{ marginTop: 12 }} role="alert">{error}</div>}
        <div className="tablewrap">
          <table>
            <thead><tr><th>{t('pl_name')}</th><th>{t('pl_type')}</th><th>{t('pl_cat')}</th><th>{t('pl_etab')}</th><th>{t('colProvince')}</th><th>{t('pl_date')}</th>{write && <th />}</tr></thead>
            <tbody>
              {(pg.rows ?? []).map((p) => (
                <tr key={p.id}>
                  <td><b style={{ color: 'var(--ink)' }}>{lang === 'ar' && p.nomCompletAr ? p.nomCompletAr : p.nomCompletFr}</b>
                    <div className="muted" style={{ fontSize: 12 }}>{p.categorie === 'ENTRAIDE' ? [p.matricule, lang === 'ar' ? p.gradeAr || p.gradeFr : p.gradeFr || p.gradeAr].filter(Boolean).join(' · ') : p.cin}</div></td>
                  <td>{t('pl_type_' + p.typePersonnel)}</td>
                  <td>{t('pl_cat_' + p.categorie)}</td>
                  <td><span className="ar">{p.etablissementNom}</span><div className="muted ar" style={{ fontSize: 12 }}>{p.associationNom}</div></td>
                  <td>{pick(lang, { nomFr: p.provinceNomFr, nomAr: p.provinceNomAr })}</td>
                  <td>{fmtDate(p.dateAffectation)}</td>
                  {write && <td><div className="row-actions">
                    <button className="btn sm" type="button" onClick={() => setDlg({ kind: 'form', p })}><Icon name="edit" size={14} />{t('edit')}</button>
                    <button className="btn sm danger" type="button" onClick={() => setDlg({ kind: 'delete', p })}><Icon name="trash" size={14} />{t('delete')}</button>
                  </div></td>}
                </tr>
              ))}
              {list && list.length === 0 && <tr><td colSpan={7} className="muted">{t('empty')}</td></tr>}
            </tbody>
          </table>
        </div>
        <Pager total={pg.total} page={pg.page} size={pg.size} onPage={pg.setPage} onSize={pg.setSize} />
      </div>
      {dlg?.kind === 'form' && <FormDialog p={dlg.p} ref_={ref} onClose={() => setDlg(null)} onSaved={() => { setDlg(null); toast(t('pl_saved')); load(); }} />}
      {dlg?.kind === 'import' && <ImportDialog ref_={ref} onClose={() => setDlg(null)} onDone={(m) => { setDlg(null); toast(m); load(); }} />}
      {dlg?.kind === 'delete' && <DeleteDialog p={dlg.p} onClose={() => setDlg(null)} onDone={() => { setDlg(null); toast(t('pl_deleted')); load(); }} />}
    </>
  );
}

/** Active établissements of the caller's perimeter, plus the (active) programmes when the caller may see them. */
function useEtabs() {
  const { me } = useAuth();
  const [etabs, setEtabs] = useState<Etablissement[]>([]);
  const [progs, setProgs] = useState<Programme[]>([]);
  useEffect(() => {
    api<Etablissement[]>('/etablissements').then(setEtabs).catch(() => {});
    if (me && seesProgrammes(me)) api<Programme[]>('/programmes?includeInactive=true').then(setProgs).catch(() => {});
  }, [me]);
  return { etabs, progs };
}

function EtabPicker({ ref_, etabs, province, setProvince, etab, setEtab, locked }: {
  ref_: RefData; etabs: Etablissement[]; province: string; setProvince: (v: string) => void; etab: string; setEtab: (v: string) => void; locked?: boolean;
}) {
  const { t, lang } = useI18n();
  const options = useMemo(() => etabs.filter((e) => !province || String(e.provinceId) === province)
    .map((e) => ({ value: String(e.id), label: e.nomAr, hint: e.associationNom })), [etabs, province]);
  return (
    <>
      <label><span>{t('pl_province')}<span className="req" aria-hidden="true">*</span></span>
        <select value={province} disabled={locked || ref_.provinces.length === 1} onChange={(e) => { setProvince(e.target.value); setEtab(''); }}>
          <option value="">{t('pl_choose')}</option>
          {ref_.provinces.map((p) => <option key={p.id} value={p.id}>{pick(lang, p)}</option>)}
        </select>
      </label>
      <label><span>{t('pl_etab')}<span className="req" aria-hidden="true">*</span></span>
        <SearchSelect id="plEtab" options={options} value={etab} onChange={setEtab} placeholder={t('pl_choose')} />
      </label>
    </>
  );
}

function ProgPicker({ progs, etab, prog, setProg, prest, setPrest }: { progs: Programme[]; etab?: Etablissement; prog: string; setProg: (v: string) => void; prest: string; setPrest: (v: string) => void }) {
  const { t, lang } = useI18n();
  const mine = progs.filter((p) => etab?.programmeIds?.includes(p.id));
  const cur = mine.find((p) => String(p.id) === prog);
  const prestations = (cur?.prestations ?? []).filter((r) => etab?.prestationIds?.includes(r.id));
  return (
    <>
      <label>{t('pl_programme')}
        <select value={prog} onChange={(e) => { setProg(e.target.value); setPrest(''); }}>
          <option value="">{t('pl_choose')}</option>
          {mine.map((p) => <option key={p.id} value={p.id}>{pick(lang, p)}</option>)}
        </select>
      </label>
      <label>{t('pl_prestation')}
        <select value={prest} disabled={!cur} onChange={(e) => setPrest(e.target.value)}>
          <option value="">{t('pl_choose')}</option>
          {prestations.map((r) => <option key={r.id} value={r.id}>{pick(lang, r)}</option>)}
        </select>
      </label>
    </>
  );
}

function FormDialog({ p, ref_, onClose, onSaved }: { p: Personnel | null; ref_: RefData; onClose: () => void; onSaved: () => void }) {
  const { me } = useAuth();
  const { t, err } = useI18n();
  const { etabs, progs } = useEtabs();
  const ext = !p || p.categorie === 'EXTERNE';
  const [province, setProvince] = useState(p ? String(p.provinceId) : ref_.provinces.length === 1 ? String(ref_.provinces[0].id) : '');
  const [etab, setEtab] = useState(p ? String(p.etablissementId) : '');
  const [typeP, setTypeP] = useState(p?.typePersonnel ?? '');
  const [nom, setNom] = useState(p?.nom ?? '');
  const [prenom, setPrenom] = useState(p?.prenom ?? '');
  const [cin, setCin] = useState(p?.cin ?? '');
  const [sexe, setSexe] = useState(p?.sexe ?? '');
  const [dob, setDob] = useState(p?.dateNaissance ?? '');
  const [pob, setPob] = useState(p?.lieuNaissance ?? '');
  const [sf, setSf] = useState(p?.situationFamiliale ?? '');
  const [children, setChildren] = useState(p?.nombreEnfants != null ? String(p.nombreEnfants) : '');
  const [email, setEmail] = useState(p?.email ?? '');
  const [phone, setPhone] = useState(p?.telephone ?? '');
  const [statut, setStatut] = useState(p?.statutAdministratif ?? '');
  const [secteur, setSecteur] = useState(p?.statutSecteur ?? '');
  const [organisme, setOrganisme] = useState(p?.statutOrganisme ?? '');
  const [niveau, setNiveau] = useState(p?.niveauScolaire ?? '');
  const [diplome, setDiplome] = useState(p?.diplome ?? '');
  const [prog, setProg] = useState(p?.programmeId ? String(p.programmeId) : '');
  const [prest, setPrest] = useState(p?.prestationId ? String(p.prestationId) : '');
  const [date, setDate] = useState(p?.dateAffectation ?? new Date().toISOString().slice(0, 10));
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const selected = etabs.find((e) => String(e.id) === etab);

  async function submit(ev: FormEvent) {
    ev.preventDefault();
    if (!etab) { setError(err('ETABLISSEMENT_NOT_FOUND')); return; }
    setBusy(true); setError('');
    const body = {
      etablissementId: Number(etab), typePersonnel: typeP, dateAffectation: date,
      programmeId: prog ? Number(prog) : null, prestationId: prest ? Number(prest) : null,
      ...(ext ? { nom, prenom, cin, sexe, dateNaissance: dob, lieuNaissance: pob, situationFamiliale: sf || null, nombreEnfants: children === '' ? null : Number(children), email, telephone: phone || null, niveauScolaire: niveau || null, diplome: diplome || null, statutAdministratif: statut, statutSecteur: statut === 'AUTRE_SECTEUR' ? secteur : null, statutOrganisme: statut === 'VOLONTAIRE_ETRANGER' ? organisme : null } : {}),
    };
    try {
      if (p) await api('/personnel/' + p.id, { method: 'PUT', body }); else await api('/personnel', { method: 'POST', body });
      onSaved();
    } catch (ex) { setError(err(ex instanceof ApiError ? ex.code : 'INTERNAL')); }
    finally { setBusy(false); }
  }

  const sel = (id: string, v: string, set: (x: string) => void, keys: string[], prefix: string) => (
    <select id={id} value={v} onChange={(e) => set(e.target.value)}>
      <option value="">{t('pl_choose')}</option>
      {keys.map((k) => <option key={k} value={k}>{t(prefix + k)}</option>)}
    </select>
  );

  return (
    <Modal title={p ? t('pl_editTitle') : t('pl_addTitle')} onClose={onClose}>
      <form onSubmit={submit} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
        {p && !ext && <p className="hint" role="status" style={{ margin: 0 }}>{t('pl_entraideNote')}</p>}
        {!ext && p && <div className="muted"><b style={{ color: 'var(--ink)' }}>{p.nomCompletFr}</b><br />{[p.matricule && `${t('pl_matricule')} ${p.matricule}`, p.gradeFr, p.echelle && `${t('pl_echelle')} ${p.echelle}`].filter(Boolean).join(' · ')}</div>}
        {ext && <>
          <h3 style={{ margin: 0 }}>{t('pl_identity')}</h3>
          <div className="grid2">
            <label><span>{t('pl_nom')}<span className="req" aria-hidden="true">*</span></span><input type="text" required maxLength={120} value={nom} onChange={(e) => setNom(e.target.value)} /></label>
            <label><span>{t('pl_prenom')}<span className="req" aria-hidden="true">*</span></span><input type="text" required maxLength={120} value={prenom} onChange={(e) => setPrenom(e.target.value)} /></label>
            <label><span>{t('pl_cin')}<span className="req" aria-hidden="true">*</span></span><input type="text" dir="ltr" required maxLength={10} placeholder="AA000000" value={cin} onChange={(e) => setCin(e.target.value.toUpperCase())} /></label>
            <label><span>{t('pl_sexe')}<span className="req" aria-hidden="true">*</span></span>
              <select required value={sexe} onChange={(e) => setSexe(e.target.value)}><option value="">{t('pl_choose')}</option><option value="M">{t('pl_sexM')}</option><option value="F">{t('pl_sexF')}</option></select></label>
            <label><span>{t('pl_dob')}<span className="req" aria-hidden="true">*</span></span><input type="date" required value={dob} onChange={(e) => setDob(e.target.value)} /></label>
            <label><span>{t('pl_pob')}<span className="req" aria-hidden="true">*</span></span><input type="text" required maxLength={120} value={pob} onChange={(e) => setPob(e.target.value)} /></label>
            <label>{t('pl_sf')}{sel('plSf', sf, setSf, SITUATIONS, 'pl_sf_')}</label>
            <label>{t('pl_children')}<input type="number" min={0} max={30} value={children} onChange={(e) => setChildren(e.target.value)} /></label>
            <label><span>{t('pl_email')}<span className="req" aria-hidden="true">*</span></span><input type="email" dir="ltr" required maxLength={190} placeholder="email@entraide.ma" value={email} onChange={(e) => setEmail(e.target.value)} /></label>
            <label>{t('pl_phone')}<input type="tel" dir="ltr" maxLength={20} placeholder="0600000000" value={phone} onChange={(e) => setPhone(e.target.value)} /></label>
          </div>
          <h3 style={{ margin: 0 }}>{t('pl_statut')}</h3>
          <fieldset style={{ border: 0, padding: 0, margin: 0 }}>
            <legend className="hint">{t('pl_statut')}<span className="req" aria-hidden="true">*</span></legend>
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginTop: 6 }}>
              {STATUTS.map((k) => <label key={k} style={{ flexDirection: 'row', alignItems: 'center', gap: 6, border: '1px solid var(--line, #ddd)', borderRadius: 8, padding: '8px 12px' }}>
                <input type="radio" name="statut" required style={{ width: 'auto' }} checked={statut === k} onChange={() => setStatut(k)} /><span>{t('pl_st_' + k)}</span></label>)}
            </div>
          </fieldset>
          <div className="grid2">
            {statut === 'AUTRE_SECTEUR' && <label><span>{t('pl_secteur')}<span className="req" aria-hidden="true">*</span></span><input type="text" required maxLength={190} value={secteur} onChange={(e) => setSecteur(e.target.value)} /></label>}
            {statut === 'VOLONTAIRE_ETRANGER' && <label><span>{t('pl_organisme')}<span className="req" aria-hidden="true">*</span></span><input type="text" required maxLength={190} value={organisme} onChange={(e) => setOrganisme(e.target.value)} /></label>}
          </div>
          <h3 style={{ margin: 0 }}>{t('pl_formation')}</h3>
          <div className="grid2">
            <label>{t('pl_niveau')}{sel('plNiveau', niveau, setNiveau, NIVEAUX, 'pl_ns_')}</label>
            <label>{t('pl_diplome')}{sel('plDiplome', diplome, setDiplome, DIPLOMES, 'pl_dp_')}</label>
          </div>
        </>}
        <h3 style={{ margin: 0 }}>{t('pl_affectation')}</h3>
        <div className="grid2">
          <EtabPicker ref_={ref_} etabs={etabs} province={province} setProvince={setProvince} etab={etab} setEtab={(v) => { setEtab(v); setProg(''); setPrest(''); }} locked={!!p && !!me && isProvince(me)} />
          <label><span>{t('pl_typeLabel')}<span className="req" aria-hidden="true">*</span></span>
            <select required value={typeP} onChange={(e) => setTypeP(e.target.value)}><option value="">{t('pl_choose')}</option>{PERSONNEL_TYPES.map((k) => <option key={k} value={k}>{t('pl_type_' + k)}</option>)}</select></label>
          {me && seesProgrammes(me) && <ProgPicker progs={progs} etab={selected} prog={prog} setProg={setProg} prest={prest} setPrest={setPrest} />}
          <label>{t('pl_dateAff')}<input type="date" required value={date} onChange={(e) => setDate(e.target.value)} /></label>
        </div>
        {error && <div className="alert bad" role="alert">{error}</div>}
        <div className="actions" style={{ marginTop: 0 }}>
          <button className="btn" type="button" onClick={onClose}>{t('cancel')}</button>
          <button className="btn primary" type="submit" disabled={busy}>{t('save')}</button>
        </div>
      </form>
    </Modal>
  );
}

/** Staff are picked from SUIVI RH; names, grades and ranks are re-read server-side at import time. */
function ImportDialog({ ref_, onClose, onDone }: { ref_: RefData; onClose: () => void; onDone: (msg: string) => void }) {
  const { me } = useAuth();
  const { t, lang, err } = useI18n();
  const { etabs, progs } = useEtabs();
  const [configured, setConfigured] = useState<boolean | null>(null);
  const [srhProvinces, setSrhProvinces] = useState<SrhProvince[]>([]);
  const [srhProv, setSrhProv] = useState('');
  const [persons, setPersons] = useState<SrhPerson[] | null>(null);
  const [sel, setSel] = useState<string[]>([]);
  const [search, setSearch] = useState('');
  const [province, setProvince] = useState(ref_.provinces.length === 1 ? String(ref_.provinces[0].id) : '');
  const [etab, setEtab] = useState('');
  const [typeP, setTypeP] = useState('');
  const [prog, setProg] = useState('');
  const [prest, setPrest] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const provLocked = !!me && isProvince(me);
  const fail = useCallback((ex: unknown) => setError(err(ex instanceof ApiError ? ex.code : 'INTERNAL')), [err]);

  useEffect(() => {
    api<{ configured: boolean }>('/suivi-rh/status').then((s) => {
      setConfigured(s.configured);
      if (s.configured) api<SrhProvince[]>('/suivi-rh/provinces').then(setSrhProvinces).catch(fail);
    }).catch(fail);
  }, [fail]);

  // auto-match the user's own province by normalised name (accents, spaces, case ignored)
  useEffect(() => {
    if (srhProv || !srhProvinces.length || !me) return;
    const mine = ref_.provinces.find((p) => String(p.id) === province) ?? ref_.provinces[0];
    if (!mine || (!provLocked && ref_.provinces.length > 1 && !province)) return;
    const keys = [normName(mine.nomFr), normName(mine.nomAr)].filter(Boolean);
    const m = srhProvinces.find((s) => keys.includes(normName(s.nameFr)) || keys.includes(normName(s.nameAr)));
    if (m) setSrhProv(String(m.id));
  }, [srhProvinces, province, srhProv, me, ref_.provinces, provLocked]);

  useEffect(() => {
    setPersons(null); setSel([]);
    if (!srhProv) return;
    api<SrhPerson[]>('/suivi-rh/persons?provinceId=' + srhProv).then(setPersons).catch(fail);
  }, [srhProv, fail]);

  const shown = useMemo(() => {
    const k = normName(search);
    return (persons ?? []).filter((p) => !k || normName(p.nameFr).includes(k) || normName(p.nameAr).includes(k) || normName(p.matricule).includes(k));
  }, [persons, search]);
  const selectable = shown.filter((p) => !p.alreadyImported).map((p) => p.ppr);
  const allOn = selectable.length > 0 && selectable.every((x) => sel.includes(x));
  const selectedEtab = etabs.find((e) => String(e.id) === etab);

  async function run() {
    setBusy(true); setError('');
    try {
      const r = await api<{ created: number; skipped: unknown[] }>('/suivi-rh/import', { method: 'POST', body: {
        etablissementId: Number(etab), typePersonnel: typeP, suiviRhProvinceId: Number(srhProv), persons: sel.map((ppr) => ({ ppr })),
        programmeId: prog ? Number(prog) : null, prestationId: prest ? Number(prest) : null } });
      onDone(t('pl_imp_done', { n: r.created, m: r.skipped.length }));
    } catch (ex) { fail(ex); }
    finally { setBusy(false); }
  }

  return (
    <Modal title={t('pl_imp_title')} onClose={onClose}>
      <div style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
        {configured === false && <div className="alert bad" role="alert">{t('pl_srh_notconfigured')}</div>}
        {configured && <>
          <div className="grid2">
            <EtabPicker ref_={ref_} etabs={etabs} province={province} setProvince={(v) => { setProvince(v); setSrhProv(''); }} etab={etab} setEtab={(v) => { setEtab(v); setProg(''); setPrest(''); }} />
            <label><span>{t('pl_typeLabel')}<span className="req" aria-hidden="true">*</span></span>
              <select value={typeP} onChange={(e) => setTypeP(e.target.value)}><option value="">{t('pl_choose')}</option>{PERSONNEL_TYPES.map((k) => <option key={k} value={k}>{t('pl_type_' + k)}</option>)}</select></label>
            {me && seesProgrammes(me) && <ProgPicker progs={progs} etab={selectedEtab} prog={prog} setProg={setProg} prest={prest} setPrest={setPrest} />}
          </div>
          <label>{t('pl_imp_province')}
            <select value={srhProv} disabled={provLocked && !!srhProv} onChange={(e) => setSrhProv(e.target.value)}>
              <option value="">{t('pl_choose')}</option>
              {srhProvinces.map((s) => <option key={s.id} value={s.id}>{(lang === 'ar' ? s.nameAr || s.nameFr : s.nameFr || s.nameAr) ?? s.id}</option>)}
            </select>
          </label>
          {!srhProv && <p className="muted" style={{ margin: 0 }}>{t('pl_imp_choose')}</p>}
          {srhProv && <>
            <div className="filters">
              <div className="field"><Icon name="search" /><input type="text" placeholder={t('pl_imp_search')} value={search} onChange={(e) => setSearch(e.target.value)} aria-label={t('pl_imp_search')} dir="auto" /></div>
              <label className="cb"><input type="checkbox" checked={allOn} onChange={(e) => setSel(e.target.checked ? Array.from(new Set([...sel, ...selectable])) : sel.filter((x) => !selectable.includes(x)))} /><span>{t('pl_imp_all')}</span></label>
            </div>
            {persons === null && <div className="center"><div className="spinner" /></div>}
            {persons && shown.length === 0 && <p className="muted">{t('pl_imp_none')}</p>}
            <div style={{ maxHeight: 280, overflow: 'auto', display: 'grid', gap: 2 }}>
              {shown.map((p) => (
                <label key={p.ppr} className="cb" style={{ opacity: p.alreadyImported ? 0.55 : 1 }}>
                  <input type="checkbox" disabled={p.alreadyImported} checked={sel.includes(p.ppr)} onChange={(e) => setSel(e.target.checked ? [...sel, p.ppr] : sel.filter((x) => x !== p.ppr))} />
                  <span><b style={{ color: 'var(--ink)' }}>{lang === 'ar' && p.nameAr ? p.nameAr : p.nameFr || p.nameAr}</b>
                    <span className="muted"> · {[p.matricule, lang === 'ar' ? p.gradeAr || p.gradeFr : p.gradeFr || p.gradeAr].filter(Boolean).join(' · ')}</span>
                    {p.alreadyImported && <em className="muted"> — {t('pl_imp_already')}</em>}</span>
                </label>
              ))}
            </div>
          </>}
        </>}
        {error && <div className="alert bad" role="alert">{error}</div>}
        <div className="actions" style={{ marginTop: 0 }}>
          <button className="btn" type="button" onClick={onClose}>{t('cancel')}</button>
          {configured && <button className="btn primary" type="button" disabled={busy || !etab || !typeP || sel.length === 0 || !srhProv} onClick={run}>{t('pl_imp_btn', { n: sel.length })}</button>}
        </div>
      </div>
    </Modal>
  );
}

function DeleteDialog({ p, onClose, onDone }: { p: Personnel; onClose: () => void; onDone: () => void }) {
  const { t, err } = useI18n();
  const [error, setError] = useState('');
  async function del() {
    try { await api('/personnel/' + p.id, { method: 'DELETE' }); onDone(); }
    catch (ex) { setError(err(ex instanceof ApiError ? ex.code : 'INTERNAL')); }
  }
  return (
    <Modal title={t('pl_deleteTitle')} onClose={onClose}>
      <p><b style={{ color: 'var(--ink)' }}>{p.nomCompletFr}</b></p>
      <p className="muted">{t('pl_deleteText')}</p>
      {error && <div className="alert bad" role="alert">{error}</div>}
      <div className="actions" style={{ marginTop: 0 }}>
        <button className="btn" type="button" onClick={onClose}>{t('cancel')}</button>
        <button className="btn danger" type="button" onClick={del}>{t('delete')}</button>
      </div>
    </Modal>
  );
}
