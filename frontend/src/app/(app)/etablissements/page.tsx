'use client';
import { FormEvent, useCallback, useEffect, useMemo, useState } from 'react';
import Link from 'next/link';
import { api, ApiError, Association, Etablissement, Personnel, Programme, RefData, SrhPerson, SrhProvince } from '@/lib/api';
import { normName } from '@/lib/personnel';
import { useAuth } from '@/lib/auth';
import { useI18n } from '@/lib/i18n';
import { Icon } from '@/lib/icons';
import { Modal } from '@/components/Modal';
import { Bounds, inBounds, MapPicker } from '@/components/MapPicker';
import { Geometry, inShape } from '@/lib/geo';
import { SearchSelect } from '@/components/SearchSelect';
import { useToast } from '@/lib/toast';
import { FICHE_CATEGORIES } from '@/lib/fiche';
import { isProvince, manages, pick, seesProgrammes } from '@/lib/util';
import { Pager } from '@/components/Pager';
import { usePaged } from '@/lib/paging';

type Dlg = { kind: 'edit'; e: Etablissement | null } | { kind: 'delete'; e: Etablissement } | null;

/** Everybody reads the établissements of their perimeter; only the ADMIN can add, change, archive or delete them. */
export default function EtablissementsPage() {
  const { me } = useAuth();
  const { t, lang, err } = useI18n();
  const toast = useToast();
  const [ref, setRef] = useState<RefData | null>(null);
  const [assos, setAssos] = useState<Association[]>([]);
  const [pickAssos, setPickAssos] = useState<Association[]>([]);
  const [list, setList] = useState<Etablissement[] | null>(null);
  const [q, setQ] = useState('');
  const [prov, setProv] = useState('');
  const [cat, setCat] = useState('');
  const [asso, setAsso] = useState('');
  const [archived, setArchived] = useState(false);
  const [dlg, setDlg] = useState<Dlg>(null);
  const [error, setError] = useState('');

  useEffect(() => { api<RefData>('/ref').then(setRef); api<Association[]>('/associations').then(setAssos); }, []);
  useEffect(() => { if (me && manages(me)) api<Association[]>('/associations?pick=true').then(setPickAssos).catch(() => {}); }, [me]);
  const load = useCallback(() => {
    const p = new URLSearchParams();
    if (q.trim()) p.set('q', q.trim());
    if (prov) p.set('provinceId', prov);
    if (cat) p.set('categoryId', cat);
    if (asso) p.set('associationId', asso);
    if (archived) p.set('includeArchived', 'true');
    api<Etablissement[]>('/etablissements?' + p).then(setList).catch((e) => setError(err(e instanceof ApiError ? e.code : 'INTERNAL')));
  }, [q, prov, cat, asso, archived, err]);
  useEffect(() => { const h = setTimeout(load, 200); return () => clearTimeout(h); }, [load]);

  const pg = usePaged(list, [q, prov, cat, asso, archived].join('|'));
  const assocOptions = useMemo(() => [{ value: '', label: t('allAssociations') }, ...assos.map((a) => ({ value: String(a.id), label: a.nomAr, hint: pick(lang, { nomFr: a.provinceNomFr, nomAr: a.provinceNomAr }) }))], [assos, t, lang]);

  async function setActive(e: Etablissement, active: boolean) {
    try { await api(`/etablissements/${e.id}/${active ? 'unarchive' : 'archive'}`, { method: 'POST' }); toast(active ? t('etabUnarchived') : t('etabArchived')); load(); }
    catch (ex) { setError(err(ex instanceof ApiError ? ex.code : 'INTERNAL')); }
  }

  if (!me || !ref) return <div className="center"><div className="spinner" /></div>;
  const admin = manages(me);
  const catName = (id: number) => { const c = ref.categories.find((x) => x.id === id); return c ? pick(lang, c) : ''; };

  return (
    <>
      <div className="top">
        <div><h1>{t('etabTitle')}</h1><p className="sub">{t('etabSub')}</p></div>
        {admin && <button className="btn primary" type="button" onClick={() => setDlg({ kind: 'edit', e: null })}><Icon name="form" size={16} />{t('etabAdd')}</button>}
      </div>
      <div className="card">
        <div className="filters">
          <div className="field"><Icon name="search" /><input type="text" placeholder={t('etabName')} value={q} onChange={(e) => setQ(e.target.value)} aria-label={t('etabName')} dir="auto" /></div>
          {ref.provinces.length > 1 && (
            <select value={prov} onChange={(e) => setProv(e.target.value)} aria-label={t('allProvinces')}>
              <option value="">{t('allProvinces')}</option>
              {ref.provinces.map((p) => <option key={p.id} value={p.id}>{pick(lang, p)}</option>)}
            </select>
          )}
          <select value={cat} onChange={(e) => setCat(e.target.value)} aria-label={t('allCategories')}>
            <option value="">{t('allCategories')}</option>
            {ref.categories.map((c) => <option key={c.id} value={c.id}>{pick(lang, c)}</option>)}
          </select>
          <div style={{ flex: '1 1 220px', minWidth: 0 }}><SearchSelect id="filterAssociation" options={assocOptions} value={asso} onChange={setAsso} placeholder={t('allAssociations')} /></div>
          {(q || prov || cat || asso || archived) && <button className="linkbtn" type="button" onClick={() => { setQ(''); setProv(''); setCat(''); setAsso(''); setArchived(false); }}>{t('resetFilters')}</button>}
          {admin && <label className="check-row"><input type="checkbox" checked={archived} onChange={(e) => setArchived(e.target.checked)} />{t('etabShowArchived')}</label>}
        </div>
        {!admin && <p className="ro-note" style={{ marginTop: 12 }}><Icon name="eye" size={16} />{t('readOnlyHint')}</p>}
        {error && <div className="alert bad" style={{ marginTop: 12 }} role="alert">{error}</div>}
        <div className="tablewrap">
          <table>
            <thead><tr><th>{t('colEtablissement')}</th><th>{t('colAssociation')}</th><th>{t('colProvince')}</th><th>{t('colCategories')}</th><th>{t('colType')}</th><th>{t('colLicense')}</th><th>{t('colBeneficiaries')}</th><th /></tr></thead>
            <tbody>
              {pg.rows?.map((e) => (
                <tr key={e.id}>
                  <td><div className="person"><span className="chip c-brand" style={{ width: 36, height: 36 }}><Icon name="etab" /></span><div><Link href={`/etablissements/${e.id}`} title={t('etab_open')}><b className="ar" style={{ color: 'var(--ink)', fontSize: 14 }}>{e.nomAr}</b></Link>{!e.actif && <div><span className="pill off">{t('etabArchivedTag')}</span></div>}</div></div></td>
                  <td className="ar" style={{ color: 'var(--ink)' }}>{e.associationNom}</td>
                  <td>{pick(lang, { nomFr: e.provinceNomFr, nomAr: e.provinceNomAr })}</td>
                  <td><span className="pill cat">{catName(e.categoryId)}</span></td>
                  <td className="ar" style={{ color: 'var(--ink)' }}>{e.typeEtablissement ?? '–'}</td>
                  <td dir="ltr" style={{ textAlign: 'start' }}>{e.numeroLicence ?? '–'}</td>
                  <td><span className="pill ok">{e.beneficiaryCount}</span></td>
                  <td><div className="row-actions">
                    <Link className="btn sm" href={`/etablissements/${e.id}`}><Icon name="eye" size={14} />{t('details')}</Link>
                    {admin && <>{!e.actif && <button className="btn sm" type="button" onClick={() => setActive(e, true)}>{t('unarchive')}</button>}
                    <button className="btn sm" type="button" onClick={() => setDlg({ kind: 'edit', e })}><Icon name="edit" size={14} />{t('edit')}</button>
                    <button className="btn sm danger" type="button" onClick={() => setDlg({ kind: 'delete', e })}><Icon name="trash" size={14} />{t('delete')}</button></>}
                  </div></td>
                </tr>
              ))}
              {list && list.length === 0 && <tr><td colSpan={8} className="muted">{t('empty')}</td></tr>}
            </tbody>
          </table>
        </div>
        <Pager total={pg.total} page={pg.page} size={pg.size} onPage={pg.setPage} onSize={pg.setSize} />
      </div>
      {dlg?.kind === 'edit' && <EditDialog e={dlg.e} ref_={ref} assocs={pickAssos} assocOptions={pickAssos.map((a) => ({ value: String(a.id), label: a.nomAr, hint: pick(lang, { nomFr: a.provinceNomFr, nomAr: a.provinceNomAr }) }))} onClose={() => setDlg(null)} onSaved={() => { setDlg(null); toast(t('etabSaved')); load(); }} />}
      {dlg?.kind === 'delete' && <DeleteDialog e={dlg.e} onClose={() => setDlg(null)} onDone={(m) => { setDlg(null); toast(m); load(); }} />}
    </>
  );
}

function EditDialog({ e, ref_, assocs, assocOptions, onClose, onSaved }: { e: Etablissement | null; ref_: RefData; assocs: Association[]; assocOptions: { value: string; label: string }[]; onClose: () => void; onSaved: () => void }) {
  const { t, lang, err } = useI18n();
  const { me } = useAuth();
  const withProgs = !!me && seesProgrammes(me);
  const [assoc, setAssoc] = useState(e && !e.associationSysteme ? String(e.associationId) : '');
  // a province account always works in its own province: automatic, not editable
  const ownProv = me && isProvince(me) && me.provinceId ? me.provinceId : null;
  const [provId, setProvId] = useState(ownProv ? String(ownProv) : e ? String(e.provinceId) : '');
  const [catId, setCatId] = useState<number | null>(e?.categoryId ?? null);
  const [nom, setNom] = useState(e?.nomAr ?? '');
  const [type, setType] = useState(e?.typeEtablissement ?? '');
  const [lic, setLic] = useState(e?.numeroLicence ?? '');
  const [progs, setProgs] = useState<Programme[]>([]);
  const [progIds, setProgIds] = useState<number[]>(e?.programmeIds ?? []);
  const [prestIds, setPrestIds] = useState<number[]>(e?.prestationIds ?? []);
  const [nomFr, setNomFr] = useState(e?.nomFr ?? '');
  const [code, setCode] = useState(e?.code ?? '');
  const [tel, setTel] = useState(e?.telephone ?? '');
  const [fax, setFax] = useState(e?.fax ?? '');
  const [adresse, setAdresse] = useState(e?.adresse ?? '');
  const [resp, setResp] = useState(e?.responsableId ? 'p:' + e.responsableId : '');
  const [srhOn, setSrhOn] = useState(false);
  const [srhProv, setSrhProv] = useState<number | null>(null);
  const [srhPersons, setSrhPersons] = useState<SrhPerson[]>([]);
  const [srhFail, setSrhFail] = useState(false);
  const [respQ, setRespQ] = useState('');
  const [staff, setStaff] = useState<Personnel[]>([]);
  const [milieu, setMilieu] = useState(e?.milieu ?? '');
  const [commune, setCommune] = useState(e?.communeId ? String(e.communeId) : '');
  type CommuneOpt = { id: number; nomAr: string; minLng?: number | null; maxLng?: number | null; minLat?: number | null; maxLat?: number | null; hasShape?: boolean };
  const [communes, setCommunes] = useState<CommuneOpt[]>([]);
  const [outMsg, setOutMsg] = useState(false);
  const [shape, setShape] = useState<Geometry | null>(null);
  const [typeLocal, setTypeLocal] = useState(e?.typeLocal ?? '');
  const [util, setUtil] = useState(e?.utilisation ?? '');
  const [loyer, setLoyer] = useState<string>(e?.loyer == null ? '' : e.loyer ? 'oui' : 'non');
  const [payeur, setPayeur] = useState(e?.loyerPayeur ?? '');
  const [montant, setMontant] = useState(e?.loyerMontant != null ? String(e.loyerMontant) : '');
  const [etat, setEtat] = useState(e?.etatConstruction ?? '');
  const [fd, setFd] = useState(!!e?.ficheDetaillee);
  const [lat, setLat] = useState(e?.latitude != null ? String(e.latitude) : '');
  const [lng, setLng] = useState(e?.longitude != null ? String(e.longitude) : '');
  const [geoMsg, setGeoMsg] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const catCode = ref_.categories.find((c) => c.id === catId)?.code;
  const showFd = !!catCode && catCode !== 'cape' && !FICHE_CATEGORIES.includes(catCode);
  // a CAPE-category centre with the programme "CAPE" (and not "UPE") has no association: its province is chosen instead
  const progName = (id: number) => (progs.find((p) => p.id === id)?.nomFr ?? '').trim().toUpperCase();
  const noAssoc = catCode === 'cape' && progIds.some((id) => progName(id) === 'CAPE') && !progIds.some((id) => progName(id) === 'UPE');
  const curAssoc = assocs.find((a) => String(a.id) === assoc);
  const curProv = ref_.provinces.find((p) => p.id === (noAssoc ? Number(provId) : (curAssoc?.provinceId ?? e?.provinceId)));
  const curProvId = curProv?.id;
  const curCommune = communes.find((c) => String(c.id) === commune);
  const bounds: Bounds | null = curCommune && curCommune.minLat != null && curCommune.maxLat != null && curCommune.minLng != null && curCommune.maxLng != null
    ? { minLat: curCommune.minLat, maxLat: curCommune.maxLat, minLng: curCommune.minLng, maxLng: curCommune.maxLng } : null;
  useEffect(() => {
    setShape(null);
    if (!curCommune?.hasShape) return;
    let alive = true;
    api<Geometry>('/ref/communes/' + curCommune.id + '/shape').then((g) => { if (alive) setShape(g); }).catch(() => {});
    return () => { alive = false; };
  }, [curCommune?.id, curCommune?.hasShape]); // eslint-disable-line react-hooks/exhaustive-deps
  const allowed = (la: number, ln: number) => (shape ? inShape(shape, la, ln) : inBounds(bounds, la, ln));
  useEffect(() => {
    if (!curProvId) { setCommunes([]); return; }
    let alive = true;
    api<CommuneOpt[]>('/ref/communes?provinceId=' + curProvId).then((l) => { if (alive) { setCommunes(l); setCommune((c) => (l.some((x) => String(x.id) === c) ? c : '')); } }).catch(() => { if (alive) setCommunes([]); });
    return () => { alive = false; };
  }, [curProvId]);
  const curRegion = ref_.regions.find((r) => r.id === curProv?.regionId);

  useEffect(() => { if (e) api<Personnel[]>('/personnel?etablissementId=' + e.id).then(setStaff).catch(() => {}); }, [e]);
  // agents of the province from SUIVI RH (when configured): the chosen one is imported with the établissement
  const provKey = curProv ? curProv.id : null;
  useEffect(() => {
    setSrhPersons([]); setSrhProv(null); setSrhFail(false);
    if (!curProv) return;
    let alive = true;
    api<{ configured: boolean }>('/suivi-rh/status').then((st) => {
      if (!alive || !st.configured) return;
      setSrhOn(true);
      return api<SrhProvince[]>('/suivi-rh/provinces').then((list) => {
        const keys = [normName(curProv.nomFr), normName(curProv.nomAr)].filter(Boolean);
        const m = list.find((x) => keys.includes(normName(x.nameFr)) || keys.includes(normName(x.nameAr)));
        if (!m || !alive) return;
        setSrhProv(m.id);
        return api<SrhPerson[]>('/suivi-rh/persons?provinceId=' + m.id).then((ps) => { if (alive) setSrhPersons(ps); });
      });
    }).catch(() => { if (alive) setSrhFail(true); });
    return () => { alive = false; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [provKey]);
  const srhChoices = srhPersons.filter((p) => !p.alreadyImported && (!respQ || normName(p.nameFr).includes(normName(respQ)) || normName(p.nameAr).includes(normName(respQ)) || normName(p.matricule).includes(normName(respQ))));
  function myPosition() {
    setGeoMsg('');
    if (!navigator.geolocation) { setGeoMsg(t('et_posDenied')); return; }
    navigator.geolocation.getCurrentPosition((g) => { setLat(g.coords.latitude.toFixed(6)); setLng(g.coords.longitude.toFixed(6)); }, () => setGeoMsg(t('et_posDenied')), { timeout: 10000 });
  }

  useEffect(() => { if (withProgs) api<Programme[]>('/programmes?includeInactive=true').then(setProgs); }, [withProgs]);
  const catProgs = progs.filter((p) => p.categoryId === catId && (p.actif || progIds.includes(p.id)));
  function chooseCat(id: number) {
    setCatId(id);
    const keep = progs.filter((p) => p.categoryId === id).map((p) => p.id);
    setProgIds((x) => x.filter((p) => keep.includes(p)));
    const okPrest = progs.filter((p) => p.categoryId === id).flatMap((p) => p.prestations.map((r) => r.id));
    setPrestIds((x) => x.filter((r) => okPrest.includes(r)));
  }
  function toggleProg(p: Programme, on: boolean) {
    setProgIds((x) => (on ? [...x, p.id] : x.filter((i) => i !== p.id)));
    if (!on) setPrestIds((x) => x.filter((r) => !p.prestations.some((q) => q.id === r)));
  }
  const toggle = (list: number[], id: number, on: boolean) => (on ? [...list, id] : list.filter((i) => i !== id));

  async function submit(ev: FormEvent) {
    ev.preventDefault();
    if (noAssoc ? !provId : !assoc) { setError(err(noAssoc ? 'PROVINCE_NOT_FOUND' : 'ASSOCIATION_NOT_FOUND')); return; }
    if (catId === null) { setError(err('INVALID_CATEGORIES')); return; }
    if (lat !== '' && lng !== '' && !allowed(Number(lat), Number(lng))) { setError(err('COORD_OUTSIDE_COMMUNE')); return; }
    setBusy(true); setError('');
    const body = { associationId: noAssoc ? null : Number(assoc), provinceId: noAssoc ? Number(provId) : null, categoryId: catId, nomAr: nom, typeEtablissement: type || null, numeroLicence: lic || null,
      communeId: commune ? Number(commune) : null, nomFr, code: code || null, telephone: tel || null, fax: fax || null, adresse, responsableId: resp.startsWith('p:') ? Number(resp.slice(2)) : null, ...(resp.startsWith('s:') ? { responsablePpr: resp.slice(2), responsableSuiviRhProvinceId: srhProv } : {}), milieu, typeLocal, utilisation: util, etatConstruction: etat, ficheDetaillee: showFd && fd,
      loyer: loyer === '' ? null : loyer === 'oui', loyerPayeur: loyer === 'oui' ? payeur : null, loyerMontant: loyer === 'oui' && montant !== '' ? Number(montant) : null,
      latitude: lat === '' ? null : Number(lat), longitude: lng === '' ? null : Number(lng), ...(withProgs ? { programmeIds: progIds, prestationIds: prestIds } : {}) };
    try {
      if (e) await api('/etablissements/' + e.id, { method: 'PUT', body }); else await api('/etablissements', { method: 'POST', body });
      onSaved();
    } catch (ex) { setError(err(ex instanceof ApiError ? ex.code : 'INTERNAL')); }
    finally { setBusy(false); }
  }

  return (
    <Modal title={e ? t('etabEdit') : t('etabAdd')} onClose={onClose} wide>
      <form onSubmit={submit} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
        <fieldset className="catset">
          <legend>{t('assocCategories')}<span className="req" aria-hidden="true">*</span> <small>({t('assocCategoriesHint')})</small></legend>
          {ref_.categories.map((c) => (
            <label key={c.id} className="cb radio"><input type="radio" name="cat" checked={catId === c.id} onChange={() => chooseCat(c.id)} /><span>{pick(lang, c)}</span></label>
          ))}
        </fieldset>
        {withProgs && <fieldset className="catset">
          <legend>{t('etab_programmes')}</legend>
          {catId === null && <p className="muted" style={{ margin: 0 }}>{t('etab_chooseCat')}</p>}
          {catId !== null && catProgs.length === 0 && <p className="muted" style={{ margin: 0 }}>{t('etab_noProgramme')}</p>}
          {catProgs.map((p) => (
            <div key={p.id}>
              <label className="cb"><input type="checkbox" checked={progIds.includes(p.id)} onChange={(ev) => toggleProg(p, ev.target.checked)} /><span>{pick(lang, p)}</span></label>
              {progIds.includes(p.id) && (
                <div style={{ paddingInlineStart: 24, display: 'grid' }}>
                  {p.prestations.filter((r) => r.actif || prestIds.includes(r.id)).map((r) => (
                    <label key={r.id} className="cb"><input type="checkbox" checked={prestIds.includes(r.id)} onChange={(ev) => setPrestIds(toggle(prestIds, r.id, ev.target.checked))} /><span>{pick(lang, r)}</span></label>
                  ))}
                </div>
              )}
            </div>
          ))}
        </fieldset>}
        {noAssoc
          ? <label><span>{t('colProvince')}{!ownProv && <span className="req" aria-hidden="true">*</span>}</span>
              {ownProv
                ? <input id="etabProvince" type="text" readOnly value={pick(lang, { nomFr: me?.provinceNomFr ?? '', nomAr: me?.provinceNomAr ?? '' })} />
                : <select id="etabProvince" required value={provId} onChange={(ev) => setProvId(ev.target.value)}><option value="">{t('pl_choose')}</option>{ref_.provinces.map((p) => <option key={p.id} value={p.id}>{pick(lang, p)}</option>)}</select>}
              <small className="hint">{t('et_noAssoc')}</small></label>
          : <label><span>{t('fAssociation')}<span className="req" aria-hidden="true">*</span></span><SearchSelect id="etabAssociation" options={assocOptions} value={assoc} onChange={setAssoc} placeholder={t('chooseAssociation')} /></label>}
        <h3 style={{ margin: 0 }}>{t('et_ident')}</h3>
        <div className="grid2">
          <label><span>{t('et_nomFr')}<span className="req" aria-hidden="true">*</span></span><input id="etabNomFr" type="text" required maxLength={255} value={nomFr} onChange={(ev) => setNomFr(ev.target.value)} /></label>
          <label><span>{t('etabName')}<span className="req" aria-hidden="true">*</span></span><input id="etabName" type="text" dir="rtl" required maxLength={255} value={nom} onChange={(ev) => setNom(ev.target.value)} /></label>
          <label>{t('et_code')}<input type="text" dir="ltr" maxLength={40} value={code} onChange={(ev) => setCode(ev.target.value)} /></label>
          <label><span>{t('et_adresse')}<span className="req" aria-hidden="true">*</span></span><input type="text" required maxLength={255} value={adresse} onChange={(ev) => setAdresse(ev.target.value)} /></label>
          <label>{t('et_tel')}<input type="tel" dir="ltr" maxLength={20} placeholder="0600000000" value={tel} onChange={(ev) => setTel(ev.target.value)} /></label>
          <label>{t('et_fax')}<input type="tel" dir="ltr" maxLength={20} value={fax} onChange={(ev) => setFax(ev.target.value)} /></label>
          <label>{t('et_resp')}
            {srhOn && srhProv != null && <input type="search" placeholder={t('et_respSearch')} value={respQ} onChange={(ev) => setRespQ(ev.target.value)} />}
            <select id="etabResp" value={resp} disabled={!e && !(srhOn && srhProv != null)} onChange={(ev) => setResp(ev.target.value)}>
              <option value="">{t('pl_choose')}</option>
              {staff.length > 0 && <optgroup label={t('et_respStaff')}>{staff.map((p) => <option key={p.id} value={'p:' + p.id}>{p.nomCompletFr}</option>)}</optgroup>}
              {srhChoices.length > 0 && <optgroup label={t('et_respSrh')}>{srhChoices.slice(0, 200).map((p) => <option key={p.ppr} value={'s:' + p.ppr}>{p.nameFr || p.nameAr} · {p.matricule ?? p.ppr}{p.gradeFr ? ' · ' + p.gradeFr : ''}</option>)}</optgroup>}
            </select>
            {srhFail && <small className="hint">{t('et_respSrhFail')}</small>}
            {!e && !(srhOn && srhProv != null) && <small className="hint">{t('et_respHint')}</small>}
            {resp.startsWith('s:') && <small className="hint">{t('et_respImport')}</small>}
          </label>
          <label><span>{t('et_commune')}<span className="req" aria-hidden="true">*</span></span>
            <select id="etabCommune" required value={commune} disabled={!curProv} onChange={(ev) => setCommune(ev.target.value)}><option value="">{t('pl_choose')}</option>{communes.map((c) => <option key={c.id} value={c.id}>{c.nomAr}</option>)}</select></label>
          <label><span>{t('et_milieu')}<span className="req" aria-hidden="true">*</span></span>
            <select id="etabMilieu" required value={milieu} onChange={(ev) => setMilieu(ev.target.value)}><option value="">{t('pl_choose')}</option>{['URBAIN', 'RURAL'].map((k) => <option key={k} value={k}>{t('et_milieu_' + k)}</option>)}</select></label>
          <label><span>{t('et_typeLocal')}<span className="req" aria-hidden="true">*</span></span>
            <select id="etabTypeLocal" required value={typeLocal} onChange={(ev) => setTypeLocal(ev.target.value)}><option value="">{t('pl_choose')}</option>{['CENTRE_SOCIAL', 'DEPOT'].map((k) => <option key={k} value={k}>{t('et_tl_' + k)}</option>)}</select></label>
          <label><span>{t('et_util')}<span className="req" aria-hidden="true">*</span></span>
            <select id="etabUtil" required value={util} onChange={(ev) => setUtil(ev.target.value)}><option value="">{t('pl_choose')}</option>{['UTILISE', 'NON_UTILISE', 'PARTIELLEMENT'].map((k) => <option key={k} value={k}>{t('et_ut_' + k)}</option>)}</select></label>
          <label><span>{t('et_etat')}<span className="req" aria-hidden="true">*</span></span>
            <select id="etabEtat" required value={etat} onChange={(ev) => setEtat(ev.target.value)}><option value="">{t('pl_choose')}</option>{['BON', 'MOYEN', 'MAUVAIS'].map((k) => <option key={k} value={k}>{t('et_ec_' + k)}</option>)}</select></label>
          {showFd && <label className="full" style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}><input type="checkbox" style={{ width: 'auto' }} checked={fd} onChange={(ev) => setFd(ev.target.checked)} /><span>{t('et_fd')}</span></label>}
          <label><span>{t('et_loyer')}<span className="req" aria-hidden="true">*</span></span>
            <select id="etabLoyer" required value={loyer} onChange={(ev) => setLoyer(ev.target.value)}><option value="">{t('pl_choose')}</option><option value="oui">{t('et_yes')}</option><option value="non">{t('et_no')}</option></select></label>
          {loyer === 'oui' && <>
            <label><span>{t('et_payeur')}<span className="req" aria-hidden="true">*</span></span><input id="etabPayeur" type="text" required maxLength={255} value={payeur} onChange={(ev) => setPayeur(ev.target.value)} /></label>
            <label><span>{t('et_montant')}<span className="req" aria-hidden="true">*</span></span><input id="etabMontant" type="number" dir="ltr" required min={0} step="0.01" value={montant} onChange={(ev) => setMontant(ev.target.value)} /></label>
          </>}
        </div>
        <label>{t('etabType')}<input id="etabType" type="text" dir="rtl" maxLength={255} value={type} onChange={(ev) => setType(ev.target.value)} /></label>
        <label>{t('etabLicense')}<input id="etabLicense" type="text" dir="ltr" maxLength={40} value={lic} onChange={(ev) => setLic(ev.target.value)} /></label>
        <h3 style={{ margin: 0 }}>{t('et_loc')}</h3>
        <div className="grid2">
          <div><span className="muted" style={{ fontSize: 13 }}>{t('et_region')}</span><div><b style={{ color: 'var(--ink)' }}>{curRegion ? pick(lang, curRegion) : '—'}</b></div></div>
          <div><span className="muted" style={{ fontSize: 13 }}>{t(noAssoc ? 'colProvince' : 'et_provinceDerived')}</span><div><b style={{ color: 'var(--ink)' }}>{curProv ? pick(lang, curProv) : '—'}</b></div></div>
          <label><span>{t('et_lat')}<span className="req" aria-hidden="true">*</span></span><input id="etabLat" type="number" dir="ltr" required step="any" placeholder="ex: 33.589" value={lat} onChange={(ev) => setLat(ev.target.value)} /></label>
          <label><span>{t('et_lng')}<span className="req" aria-hidden="true">*</span></span><input id="etabLng" type="number" dir="ltr" required step="any" placeholder="ex: -7.603" value={lng} onChange={(ev) => setLng(ev.target.value)} /></label>
        </div>
        <div><button className="btn sm" type="button" onClick={myPosition}><Icon name="pin" size={14} />{t('et_myPos')}</button> <small className="hint">{geoMsg || t('et_mapHint')}</small></div>
        <MapPicker lat={lat} lng={lng} bounds={bounds} shape={shape} onReject={() => setOutMsg(true)} onPick={(a, b) => { setOutMsg(false); setLat(String(a)); setLng(String(b)); }} />
        {(bounds || shape) && <small className={outMsg || (lat !== '' && lng !== '' && !allowed(Number(lat), Number(lng))) ? 'hint bad' : 'hint'} style={outMsg || (lat !== '' && lng !== '' && !allowed(Number(lat), Number(lng))) ? { color: 'var(--bad, #b3261e)' } : undefined}>{t('et_inCommune')}</small>}
        {error && <div className="alert bad" role="alert">{error}</div>}
        <div className="actions" style={{ marginTop: 0 }}>
          <button className="btn" type="button" onClick={onClose}>{t('cancel')}</button>
          <button className="btn primary" id="etabSave" type="submit" disabled={busy}>{t('save')}</button>
        </div>
      </form>
    </Modal>
  );
}

function DeleteDialog({ e, onClose, onDone }: { e: Etablissement; onClose: () => void; onDone: (msg: string) => void }) {
  const { t, err } = useI18n();
  const [error, setError] = useState('');
  const blocked = e.beneficiaryCount > 0;
  async function del() {
    try { await api('/etablissements/' + e.id, { method: 'DELETE' }); onDone(t('etabDeleted')); }
    catch (ex) { setError(err(ex instanceof ApiError ? ex.code : 'INTERNAL')); }
  }
  async function archive() {
    try { await api(`/etablissements/${e.id}/archive`, { method: 'POST' }); onDone(t('etabArchived')); }
    catch (ex) { setError(err(ex instanceof ApiError ? ex.code : 'INTERNAL')); }
  }
  return (
    <Modal title={t('etabDeleteTitle')} onClose={onClose}>
      <p><b className="ar" style={{ color: 'var(--ink)', fontSize: 14 }}>{e.nomAr}</b></p>
      <p className="muted">{blocked ? t('etabDeleteBlocked', { n: e.beneficiaryCount }) : t('etabDeleteOk')}</p>
      {error && <div className="alert bad" role="alert">{error}</div>}
      <div className="actions" style={{ marginTop: 0 }}>
        <button className="btn" type="button" onClick={onClose}>{t('cancel')}</button>
        {blocked ? (e.actif && <button className="btn primary" type="button" onClick={archive}>{t('archive')}</button>) : <button className="btn danger" type="button" onClick={del}>{t('delete')}</button>}
      </div>
    </Modal>
  );
}
