'use client';
import Link from 'next/link';
import { FormEvent, useCallback, useEffect, useState } from 'react';
import { useParams, useRouter } from 'next/navigation';
import { api, ApiError, Etablissement, Programme, RefData, uploadFile } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { useI18n } from '@/lib/i18n';
import { Icon } from '@/lib/icons';
import { Modal } from '@/components/Modal';
import { MapPicker } from '@/components/MapPicker';
import { useToast } from '@/lib/toast';
import { canWrite, fmtDate, fmtDateTime, pick, seesProgrammes } from '@/lib/util';
import { ALLOWED_FILE_TYPES, fmtSize, MAX_FILE_BYTES, MAX_FILES_PER_ENTRY, SuiviFile } from '@/lib/suivi';

interface Subvention { id: number; annee: number; montant: number; updatedAt: string; updatedBy?: string }
interface Audit { id: number; recommandation: string; files: SuiviFile[]; createdAt: string; createdBy?: string; updatedAt: string }
const money = (n: number) => n.toLocaleString('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 }) + ' DH';
const fileProblem = (f: File) => (f.size === 0 ? 'FILE_EMPTY' : f.size > MAX_FILE_BYTES ? 'FILE_TOO_LARGE' : f.type && !ALLOWED_FILE_TYPES.includes(f.type) ? 'FILE_TYPE' : null);

/** Fiche of an établissement: identity, programmes and prestations, subventions (one per year) and audits (recommendation + attachments). */
export default function EtablissementPage() {
  const { me } = useAuth();
  const { t, lang, err } = useI18n();
  const toast = useToast();
  const router = useRouter();
  const { id } = useParams<{ id: string }>();
  const [e, setE] = useState<Etablissement | null>(null);
  const [ref, setRef] = useState<RefData | null>(null);
  const [progs, setProgs] = useState<Programme[]>([]);
  const [subs, setSubs] = useState<Subvention[] | null>(null);
  const [audits, setAudits] = useState<Audit[] | null>(null);
  const [error, setError] = useState('');
  const [subDlg, setSubDlg] = useState<{ s: Subvention | null } | null>(null);
  const [audDlg, setAudDlg] = useState<{ a: Audit | null } | null>(null);
  const fail = useCallback((x: unknown) => setError(err(x instanceof ApiError ? x.code : 'INTERNAL')), [err]);

  useEffect(() => {
    api<Etablissement[]>('/etablissements?includeArchived=true').then((l) => { const f = l.find((x) => String(x.id) === id); if (f) setE(f); else router.replace('/etablissements'); }).catch(() => router.replace('/etablissements'));
    api<RefData>('/ref').then(setRef);
    api<Programme[]>('/programmes').then(setProgs);
  }, [id, router]);
  const loadSubs = useCallback(() => { api<Subvention[]>(`/etablissements/${id}/subventions`).then(setSubs).catch(fail); }, [id, fail]);
  const loadAudits = useCallback(() => { api<Audit[]>(`/etablissements/${id}/audits`).then(setAudits).catch(fail); }, [id, fail]);
  useEffect(() => { loadSubs(); loadAudits(); }, [loadSubs, loadAudits]);

  if (!e || !me || !ref) return <div className="center"><div className="spinner" /></div>;
  const write = canWrite(me);
  const cat = ref.categories.find((c) => c.id === e.categoryId);
  const mine = progs.filter((p) => e.programmeIds?.includes(p.id));

  async function delSub(s: Subvention) {
    if (!window.confirm(t('sub_confirmDelete'))) return;
    try { await api('/subventions/' + s.id, { method: 'DELETE' }); toast(t('sub_deleted')); loadSubs(); } catch (x) { fail(x); }
  }
  async function delAudit(a: Audit) {
    if (!window.confirm(t('aud_confirmDelete'))) return;
    try { await api('/etab-audits/' + a.id, { method: 'DELETE' }); toast(t('aud_deleted')); loadAudits(); } catch (x) { fail(x); }
  }
  async function delFile(fid: number) {
    if (!window.confirm(t('sv_confirmFile'))) return;
    try { await api('/etab-audits/files/' + fid, { method: 'DELETE' }); toast(t('sv_fileRemoved')); loadAudits(); } catch (x) { fail(x); }
  }
  async function attach(a: Audit, f: File | undefined) {
    if (!f) return;
    const p = fileProblem(f);
    if (p) { setError(err(p)); return; }
    try { await uploadFile(`/etab-audits/${a.id}/files`, f); toast(t('sv_fileAdded')); loadAudits(); } catch (x) { fail(x); }
  }

  return (
    <>
      <div className="top">
        <div><h1 dir="auto">{e.nomAr}</h1><p className="sub">{e.associationNom} · {pick(lang, { nomFr: e.provinceNomFr, nomAr: e.provinceNomAr })}{cat ? ' · ' + pick(lang, cat) : ''}</p></div>
        <Link className="btn" href="/etablissements">{t('etab_back')}</Link>
      </div>
      {error && <div className="alert bad" role="alert" style={{ marginBottom: 12 }}>{error}</div>}

      <div className="card" style={{ marginBottom: 16 }}>
        <div className="head"><h2>{t('et_info')}</h2></div>
        <dl className="kv" style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill,minmax(220px,1fr))', gap: '10px 20px', margin: 0 }}>
          {([
            ['et_nomFr', e.nomFr], ['etabName', e.nomAr], ['et_code', e.code], ['et_adresse', e.adresse], ['et_tel', e.telephone], ['et_fax', e.fax], ['et_resp', e.responsableNom],
            ['et_milieu', e.milieu && t('et_milieu_' + e.milieu)], ['et_typeLocal', e.typeLocal && t('et_tl_' + e.typeLocal)], ['et_util', e.utilisation && t('et_ut_' + e.utilisation)],
            ['et_etat', e.etatConstruction && t('et_ec_' + e.etatConstruction)], ['et_loyer', e.loyer == null ? '' : e.loyer ? t('et_yes') : t('et_no')],
            ...(e.loyer ? [['et_payeur', e.loyerPayeur], ['et_montant', e.loyerMontant != null ? e.loyerMontant.toLocaleString('fr-FR') + ' MAD' : '']] : []),
          ] as [string, string | undefined][]).map(([k, v]) => (
            <div key={k}><dt className="muted" style={{ fontSize: 12 }}>{t(k)}</dt><dd style={{ margin: 0, color: 'var(--ink)', fontWeight: 600 }} dir="auto">{v || '—'}</dd></div>
          ))}
        </dl>
        {e.latitude != null && e.longitude != null
          ? <div style={{ marginTop: 14 }}><MapPicker lat={String(e.latitude)} lng={String(e.longitude)} readOnly height={260} /></div>
          : <p className="muted" style={{ marginBottom: 0 }}>{t('et_noPos')}</p>}
      </div>

      {seesProgrammes(me) && <div className="card">
        <div className="head"><h2>{t('etab_programmes')}</h2></div>
        {mine.length === 0 && <p className="muted">{t('etab_none')}</p>}
        <div style={{ display: 'grid', gap: 8 }}>
          {mine.map((p) => (
            <div key={p.id}><b style={{ color: 'var(--ink)' }}>{pick(lang, p)}</b>
              <ul style={{ margin: '4px 0 0', paddingInlineStart: 18 }}>
                {p.prestations.filter((r) => e.prestationIds?.includes(r.id)).map((r) => <li key={r.id}>{pick(lang, r)}</li>)}
              </ul>
            </div>
          ))}
        </div>
      </div>}

      <div className="card" style={{ marginTop: 16 }}>
        <div className="head"><h2>{t('sub_title')}</h2>{write && <button className="btn primary sm" type="button" onClick={() => setSubDlg({ s: null })}><Icon name="form" size={14} />{t('sub_add')}</button>}</div>
        {subs && subs.length === 0 && <p className="muted">{t('sub_empty')}</p>}
        {subs && subs.length > 0 && (
          <div className="tablewrap"><table>
            <thead><tr><th>{t('sub_year')}</th><th>{t('sub_amount')}</th><th>{t('sv_by')}</th>{write && <th />}</tr></thead>
            <tbody>{subs.map((s) => (
              <tr key={s.id}><td>{s.annee}</td><td dir="ltr" style={{ textAlign: 'start' }}>{money(s.montant)}</td><td className="muted">{s.updatedBy ?? ''} {fmtDateTime(s.updatedAt)}</td>
                {write && <td><div className="row-actions">
                  <button className="btn sm" type="button" onClick={() => setSubDlg({ s })}><Icon name="edit" size={14} />{t('edit')}</button>
                  <button className="btn sm danger" type="button" onClick={() => delSub(s)}><Icon name="trash" size={14} />{t('delete')}</button>
                </div></td>}
              </tr>))}</tbody>
          </table></div>
        )}
      </div>

      <div className="card" style={{ marginTop: 16 }}>
        <div className="head"><h2>{t('aud_title')}</h2>{write && <button className="btn primary sm" type="button" onClick={() => setAudDlg({ a: null })}><Icon name="form" size={14} />{t('aud_add')}</button>}</div>
        {audits && audits.length === 0 && <p className="muted">{t('aud_empty')}</p>}
        <div style={{ display: 'grid', gap: 12 }}>
          {audits?.map((a) => (
            <div className="chk" key={a.id} style={{ background: 'var(--bg)' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', gap: 8, flexWrap: 'wrap' }}>
                <span className="muted" style={{ fontSize: 12.5 }}>{fmtDate(a.createdAt)}{a.createdBy ? ` ${t('sv_by')} ${a.createdBy}` : ''}</span>
                {write && <div className="row-actions">
                  <button className="btn sm" type="button" onClick={() => setAudDlg({ a })}><Icon name="edit" size={14} />{t('edit')}</button>
                  <button className="btn sm danger" type="button" onClick={() => delAudit(a)}><Icon name="trash" size={14} />{t('delete')}</button>
                </div>}
              </div>
              <div><span className="muted" style={{ fontSize: 12 }}>{t('aud_reco')}</span><div style={{ whiteSpace: 'pre-wrap', color: 'var(--ink)' }}>{a.recommandation}</div></div>
              <div>
                <span className="muted" style={{ fontSize: 12 }}>{t('sv_files')}</span>
                <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginTop: 4, alignItems: 'center' }}>
                  {a.files.map((f) => (
                    <span className="pill cat" key={f.id}>
                      <a href={`/api/etab-audits/files/${f.id}`} download title={t('sv_download')}>{f.name}</a> · {fmtSize(f.size)}
                      {write && <button type="button" className="linkbtn" aria-label={t('delete')} onClick={() => delFile(f.id)}>×</button>}
                    </span>
                  ))}
                  {write && a.files.length < MAX_FILES_PER_ENTRY && (
                    <label className="btn sm" style={{ cursor: 'pointer' }}><Icon name="download" size={14} />{t('sv_attach')}
                      <input type="file" hidden accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" onChange={(ev) => { attach(a, ev.target.files?.[0]); ev.target.value = ''; }} />
                    </label>
                  )}
                </div>
              </div>
            </div>
          ))}
        </div>
        {write && <p className="hint" style={{ marginTop: 12 }}>{t('sv_fileHint')}</p>}
      </div>

      {subDlg && <SubventionDialog etabId={e.id} s={subDlg.s} onClose={() => setSubDlg(null)} onSaved={() => { setSubDlg(null); toast(t('sub_saved')); loadSubs(); }} />}
      {audDlg && <AuditDialog etabId={e.id} a={audDlg.a} onClose={() => setAudDlg(null)} onSaved={() => { setAudDlg(null); toast(t('aud_saved')); loadAudits(); }} />}
    </>
  );
}

function SubventionDialog({ etabId, s, onClose, onSaved }: { etabId: number; s: Subvention | null; onClose: () => void; onSaved: () => void }) {
  const { t, err } = useI18n();
  const [annee, setAnnee] = useState(s ? String(s.annee) : String(new Date().getFullYear()));
  const [montant, setMontant] = useState(s ? String(s.montant) : '');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  async function submit(ev: FormEvent) {
    ev.preventDefault();
    setBusy(true); setError('');
    const body = { annee: Number(annee), montant: Number(montant.replace(',', '.')) };
    try {
      if (s) await api('/subventions/' + s.id, { method: 'PUT', body }); else await api(`/etablissements/${etabId}/subventions`, { method: 'POST', body });
      onSaved();
    } catch (x) { setError(err(x instanceof ApiError ? x.code : 'INTERNAL')); } finally { setBusy(false); }
  }
  return (
    <Modal title={t(s ? 'sub_edit' : 'sub_add')} onClose={onClose}>
      <form onSubmit={submit} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
        <label><span>{t('sub_year')}<span className="req" aria-hidden="true">*</span></span><input type="number" required min={1990} max={new Date().getFullYear() + 1} value={annee} onChange={(e) => setAnnee(e.target.value)} /></label>
        <label><span>{t('sub_amount')}<span className="req" aria-hidden="true">*</span></span><input type="number" required min={0} step="0.01" inputMode="decimal" value={montant} onChange={(e) => setMontant(e.target.value)} /></label>
        {error && <div className="alert bad" role="alert">{error}</div>}
        <div className="actions" style={{ marginTop: 0 }}>
          <button className="btn" type="button" onClick={onClose}>{t('cancel')}</button>
          <button className="btn primary" type="submit" disabled={busy}>{t('save')}</button>
        </div>
      </form>
    </Modal>
  );
}

function AuditDialog({ etabId, a, onClose, onSaved }: { etabId: number; a: Audit | null; onClose: () => void; onSaved: () => void }) {
  const { t, err } = useI18n();
  const [reco, setReco] = useState(a?.recommandation ?? '');
  const [pending, setPending] = useState<File[]>([]);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const room = MAX_FILES_PER_ENTRY - (a?.files.length ?? 0);
  function pick(list: FileList | null) {
    if (!list) return;
    const next = [...pending];
    for (const f of Array.from(list)) { const p = fileProblem(f); if (p) { setError(err(p)); return; } if (next.length < room) next.push(f); }
    setError(''); setPending(next);
  }
  async function submit(ev: FormEvent) {
    ev.preventDefault();
    setBusy(true); setError('');
    try {
      let auditId = a?.id;
      if (a) await api('/etab-audits/' + a.id, { method: 'PUT', body: { recommandation: reco } });
      else auditId = (await api<{ id: number }>(`/etablissements/${etabId}/audits`, { method: 'POST', body: { recommandation: reco } })).id;
      for (const f of pending) await uploadFile(`/etab-audits/${auditId}/files`, f);
      onSaved();
    } catch (x) { setError(err(x instanceof ApiError ? x.code : 'INTERNAL')); } finally { setBusy(false); }
  }
  return (
    <Modal title={t(a ? 'aud_edit' : 'aud_add')} onClose={onClose}>
      <form onSubmit={submit} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
        <label><span>{t('aud_reco')}<span className="req" aria-hidden="true">*</span></span><textarea required rows={5} maxLength={8000} value={reco} onChange={(e) => setReco(e.target.value)} /></label>
        {room > 0 && (
          <div><span className="lbl">{t('sv_files')}</span>
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center', marginTop: 6 }}>
              <label className="btn sm" style={{ cursor: 'pointer' }}><Icon name="download" size={14} />{t('sv_choose')}
                <input type="file" hidden multiple accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" onChange={(e) => { pick(e.target.files); e.target.value = ''; }} />
              </label>
              {pending.map((f, i) => <span key={i} className="pill cat">{f.name} · {fmtSize(f.size)}<button type="button" className="linkbtn" onClick={() => setPending(pending.filter((_, k) => k !== i))}>×</button></span>)}
            </div>
            <p className="hint">{t('sv_fileHint')}</p>
          </div>
        )}
        {error && <div className="alert bad" role="alert">{error}</div>}
        <div className="actions" style={{ marginTop: 0 }}>
          <button className="btn" type="button" onClick={onClose}>{t('cancel')}</button>
          <button className="btn primary" type="submit" disabled={busy}>{t('save')}</button>
        </div>
      </form>
    </Modal>
  );
}
