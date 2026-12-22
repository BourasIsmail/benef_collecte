'use client';
import Link from 'next/link';
import { Fragment, useCallback, useEffect, useMemo, useState } from 'react';
import { useParams, useRouter } from 'next/navigation';
import { api, ApiError, Beneficiary, uploadFile } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { useI18n } from '@/lib/i18n';
import { Icon } from '@/lib/icons';
import { Modal } from '@/components/Modal';
import { useToast } from '@/lib/toast';
import { canWrite, fmtDateTime, fmtDate, todayIso } from '@/lib/util';
import { ALLOWED_FILE_TYPES, fmtSize, MAX_FILE_BYTES, MAX_FILES_PER_ENTRY, MENU, SUIVI, SuiviDef, SuiviEntry, SuiviKind, EtabOption } from '@/lib/suivi';

export default function SuiviPage() {
  const { me } = useAuth();
  const { t, lang, err } = useI18n();
  const toast = useToast();
  const router = useRouter();
  const { id } = useParams<{ id: string }>();
  const [b, setB] = useState<Beneficiary | null>(null);
  const [counts, setCounts] = useState<Record<string, number>>({});
  const [tab, setTab] = useState<SuiviKind>('PRESTATION');
  const [entries, setEntries] = useState<SuiviEntry[] | null>(null);
  const [error, setError] = useState('');
  const [editing, setEditing] = useState<{ entry?: SuiviEntry } | null>(null);
  const [toDelete, setToDelete] = useState<SuiviEntry | null>(null);
  const def = useMemo(() => SUIVI.find((d) => d.kind === tab)!, [tab]);
  const write = !!me && canWrite(me) && b?.categoryCode === 'cape';
  const lbl = (o: { fr: string; ar: string }) => (lang === 'ar' ? o.ar : o.fr);
  const fail = useCallback((e: unknown) => setError(err(e instanceof ApiError ? e.code : 'INTERNAL')), [err]);

  useEffect(() => { api<Beneficiary>('/beneficiaries/' + id).then((x) => { if (x.categoryCode !== 'cape' && !x.suiviAvailable) router.replace('/beneficiaries'); else setB(x); }).catch(() => router.replace('/beneficiaries')); }, [id, router]);
  const loadCounts = useCallback(() => { api<Record<string, number>>(`/beneficiaries/${id}/suivi`).then(setCounts).catch(fail); }, [id, fail]);
  const loadEntries = useCallback(() => { setEntries(null); api<SuiviEntry[]>(`/beneficiaries/${id}/suivi/${tab}`).then(setEntries).catch(fail); }, [id, tab, fail]);
  useEffect(() => { if (b) loadCounts(); }, [b, loadCounts]);
  useEffect(() => { if (b) loadEntries(); }, [b, loadEntries]);
  const refresh = () => { loadCounts(); loadEntries(); };

  async function remove() {
    if (!toDelete) return;
    try { await api(`/suivi/${toDelete.id}`, { method: 'DELETE' }); toast(t('sv_deleted')); refresh(); } catch (e) { fail(e); }
    setToDelete(null);
  }
  async function removeFile(fileId: number) {
    if (!window.confirm(t('sv_confirmFile'))) return;
    try { await api(`/suivi/files/${fileId}`, { method: 'DELETE' }); toast(t('sv_fileRemoved')); loadEntries(); } catch (e) { fail(e); }
  }
  async function attach(entryId: number, file: File | undefined) {
    if (!file) return;
    const problem = fileProblem(file);
    if (problem) { setError(err(problem)); return; }
    try { await uploadFile(`/suivi/${entryId}/files`, file); toast(t('sv_fileAdded')); loadEntries(); } catch (e) { fail(e); }
  }

  if (!b || !me) return <div className="center"><div className="spinner" /></div>;
  return (
    <>
      <div className="top">
        <div><h1>{t('sv_title')}</h1><p className="sub">{b.nomFr} {b.prenomFr} · <span className="ar">{b.etablissementNom}</span>{b.orientePar && <> · {t('sv_orientedBy')} <span className="ar">{b.orientePar}</span></>}</p></div>
        <div className="row-actions">
          {write && <Link className="btn" href={`/beneficiaries/${b.id}`}><Icon name="edit" size={14} />{t('edit')}</Link>}
          <Link className="btn" href="/beneficiaries">{t('sv_back')}</Link>
        </div>
      </div>
      {b.categoryCode !== 'cape' && <p className="hint" role="status" style={{ marginBottom: 12 }}>{t('sv_frozen')}</p>}
      <div className="tabs" role="tablist">
        {MENU.map((k) => SUIVI.find((x) => x.kind === k)!).map((d) => (
          <button key={d.kind} type="button" role="tab" aria-selected={d.kind === tab} aria-current={d.kind === tab ? 'page' : undefined} onClick={() => setTab(d.kind)}>
            {lbl(d)}<span className="pill" style={{ marginInlineStart: 6 }}>{counts[d.kind] ?? 0}</span>
          </button>
        ))}
      </div>
      <div className="card">
        <div className="head"><h2>{lbl(def)}</h2>{write && <button className="btn primary sm" type="button" onClick={() => setEditing({})}><Icon name="form" size={14} />{t('sv_add')}</button>}</div>
        {error && <div className="alert bad" role="alert" style={{ marginBottom: 12 }}>{error}</div>}
        {!entries && <div className="idle"><div className="spinner" /></div>}
        {entries && entries.length === 0 && <p className="muted">{t('sv_empty')}</p>}
        <div style={{ display: 'grid', gap: 12 }}>
          {entries?.map((e) => (
            <div className="chk" key={e.id} style={{ background: 'var(--bg)' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', gap: 8, flexWrap: 'wrap' }}>
                <span className="muted" style={{ fontSize: 12.5 }}>{e.entryDate ? fmtDate(e.entryDate) + ' · ' : ''}{fmtDateTime(e.createdAt)}{e.createdBy ? ` ${t('sv_by')} ${e.createdBy}` : ''}</span>
                {write && <div className="row-actions">
                  <button className="btn sm" type="button" onClick={() => setEditing({ entry: e })}><Icon name="edit" size={14} />{t('edit')}</button>
                  <button className="btn sm danger" type="button" onClick={() => setToDelete(e)}><Icon name="trash" size={14} />{t('delete')}</button>
                </div>}
              </div>
              <dl style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill,minmax(min(100%,230px),1fr))', gap: '10px 18px', margin: 0 }}>
                {def.fields.filter((f) => e.data[f.key] && (!f.showIf || f.showIf(e.data))).map((f) => { const raw = lang === 'ar' && f.arKey && e.data[f.arKey] ? e.data[f.arKey] : e.data[f.key]; return (
                  <div key={f.key} style={f.kind === 'long' ? { gridColumn: '1/-1' } : undefined}>
                    <dt className="muted" style={{ fontSize: 12 }}>{lbl(f)}</dt>
                    <dd style={{ margin: 0, whiteSpace: 'pre-wrap', color: 'var(--ink)' }}>{f.kind === 'date' ? fmtDate(raw) : f.kind === 'select' ? (() => { const x = f.options?.find((q) => q.v === raw); return x ? lbl(x) : raw; })() : raw}</dd>
                  </div>
                ); })}
              </dl>
              {def.files && (
                <div>
                  <span className="muted" style={{ fontSize: 12 }}>{t('sv_files')}</span>
                  <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginTop: 4, alignItems: 'center' }}>
                    {e.files.map((f) => (
                      <span className="pill cat" key={f.id}>
                        <a href={`/api/suivi/files/${f.id}`} download title={t('sv_download')}>{f.name}</a> · {fmtSize(f.size)}
                        {write && <button type="button" className="linkbtn" aria-label={t('delete')} onClick={() => removeFile(f.id)}>×</button>}
                      </span>
                    ))}
                    {write && e.files.length < MAX_FILES_PER_ENTRY && (
                      <label className="btn sm" style={{ cursor: 'pointer' }}>
                        <Icon name="download" size={14} />{t('sv_attach')}
                        <input type="file" hidden accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" onChange={(ev) => { attach(e.id, ev.target.files?.[0]); ev.target.value = ''; }} />
                      </label>
                    )}
                  </div>
                </div>
              )}
            </div>
          ))}
        </div>
        {def.files && write && <p className="hint" style={{ marginTop: 12 }}>{t('sv_fileHint')}</p>}
      </div>
      {editing && <EntryModal def={def} beneficiaryId={b.id} entry={editing.entry} onClose={() => setEditing(null)} onSaved={() => { setEditing(null); toast(t('sv_saved')); refresh(); }} />}
      {toDelete && (
        <Modal title={t('delete')} onClose={() => setToDelete(null)}>
          <p>{t('sv_confirmDelete')}</p>
          <div className="actions" style={{ marginTop: 0 }}><button className="btn" type="button" onClick={() => setToDelete(null)}>{t('cancel')}</button><button className="btn danger" type="button" onClick={remove}>{t('delete')}</button></div>
        </Modal>
      )}
    </>
  );
}

function fileProblem(f: File): string | null {
  if (f.size === 0) return 'FILE_EMPTY';
  if (f.size > MAX_FILE_BYTES) return 'FILE_TOO_LARGE';
  if (f.type && !ALLOWED_FILE_TYPES.includes(f.type)) return 'FILE_TYPE';
  return null;
}

function EntryModal({ def, beneficiaryId, entry, onClose, onSaved }: { def: SuiviDef; beneficiaryId: number; entry?: SuiviEntry; onClose: () => void; onSaved: () => void }) {
  const { t, lang, err } = useI18n();
  const [data, setData] = useState<Record<string, string>>(entry?.data ?? {});
  const [pending, setPending] = useState<File[]>([]);
  const optPath = def.kind === 'PRESTATION' ? 'prestation-options' : def.kind === 'ORIENTATION' ? 'orientation-options' : '';
  const [etabs, setEtabs] = useState<EtabOption[] | null>(optPath ? null : []);
  useEffect(() => { if (optPath) api<EtabOption[]>(`/beneficiaries/${beneficiaryId}/${optPath}`).then(setEtabs).catch(() => setEtabs([])); }, [optPath, beneficiaryId]);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const curEtab = etabs?.find((x) => String(x.id) === data.etablissementId);
  const room = MAX_FILES_PER_ENTRY - (entry?.files.length ?? 0);

  function pick(list: FileList | null) {
    if (!list) return;
    const next = [...pending];
    for (const f of Array.from(list)) {
      const p = fileProblem(f);
      if (p) { setError(err(p)); return; }
      if (next.length < room) next.push(f);
    }
    setError(''); setPending(next);
  }
  async function save() {
    setError(''); setBusy(true);
    try {
      const saved = entry
        ? await api<SuiviEntry>(`/suivi/${entry.id}`, { method: 'PUT', body: { data } })
        : await api<SuiviEntry>(`/beneficiaries/${beneficiaryId}/suivi/${def.kind}`, { method: 'POST', body: { data } });
      for (const f of pending) await uploadFile(`/suivi/${saved.id}/files`, f);
      onSaved();
    } catch (e) { setError(err(e instanceof ApiError ? e.code : 'INTERNAL')); } finally { setBusy(false); }
  }
  return (
    <Modal title={`${lang === 'ar' ? def.ar : def.fr} · ${t(entry ? 'sv_editEntry' : 'sv_newEntry')}`} onClose={onClose}>
      <div className="fields" style={{ maxHeight: '60vh', overflowY: 'auto', paddingInlineEnd: 4 }}>
        {def.kind === 'PRESTATION' && <>
          <label className="full"><span>{t('sv_etab')}<span className="req" aria-hidden="true">*</span></span>
            <select required value={data.etablissementId ?? ''} onChange={(e) => setData({ ...data, etablissementId: e.target.value, programmeId: '', prestationId: '' })}>
              <option value="">{t('pl_choose')}</option>
              {etabs?.map((x) => <option key={x.id} value={x.id}>{lang === 'ar' || !x.nomFr ? x.nomAr : x.nomFr} — {x.associationNom}</option>)}
            </select></label>
          <label><span>{t('sv_programme')}<span className="req" aria-hidden="true">*</span></span>
            <select required value={data.programmeId ?? ''} disabled={!data.etablissementId} onChange={(e) => setData({ ...data, programmeId: e.target.value, prestationId: '' })}>
              <option value="">{t('pl_choose')}</option>
              {curEtab?.programmes.map((p) => <option key={p.id} value={p.id}>{lang === 'ar' && p.nomAr ? p.nomAr : p.nomFr}</option>)}
            </select></label>
          <label><span>{t('sv_prestation')}<span className="req" aria-hidden="true">*</span></span>
            <select required value={data.prestationId ?? ''} disabled={!data.programmeId} onChange={(e) => setData({ ...data, prestationId: e.target.value })}>
              <option value="">{t('pl_choose')}</option>
              {curEtab?.programmes.find((p) => String(p.id) === data.programmeId)?.prestations.map((p) => <option key={p.id} value={p.id}>{lang === 'ar' && p.nomAr ? p.nomAr : p.nomFr}</option>)}
            </select></label>
          {curEtab && curEtab.programmes.length === 0 && <p className="hint full">{t('sv_noCatalog')}</p>}
        </>}
        {def.fields.filter((f) => !f.display && (!f.showIf || f.showIf(data))).map((f) => (
          <Fragment key={f.key}>
          <label className={f.kind === 'long' ? 'full' : ''}><span>{lang === 'ar' ? f.ar : f.fr}{(f.required || (def.kind === 'ORIENTATION' && (f.key === 'orientation' || f.key === 'dateOrientation'))) && <span className="req" aria-hidden="true">*</span>}</span>
            {f.kind === 'select'
              ? <select value={data[f.key] ?? ''} onChange={(e) => setData({ ...data, [f.key]: e.target.value, ...(f.key === 'situationMedicale' && e.target.value !== 'HANDICAP' ? { typeHandicap: '' } : {}) })}>
                  <option value="">—</option>
                  {f.options?.map((q) => <option key={q.v} value={q.v}>{lang === 'ar' ? q.ar : q.fr}</option>)}
                </select>
              : f.kind === 'long'
              ? <textarea rows={3} maxLength={4000} value={data[f.key] ?? ''} onChange={(e) => setData({ ...data, [f.key]: e.target.value })} />
              : <input type={f.kind === 'date' ? 'date' : f.kind === 'email' ? 'email' : 'text'} max={f.kind === 'date' ? todayIso() : undefined} min={f.kind === 'date' ? '1900-01-01' : undefined} maxLength={4000}
                  value={data[f.key] ?? ''} onChange={(e) => setData({ ...data, [f.key]: e.target.value })} />}
          </label>
          {f.key === 'orientation' && data.orientation === 'INTERNE' && (

          <label className="full"><span>{t('sv_etabAccueil')}<span className="req" aria-hidden="true">*</span></span>
            <select required value={data.etablissementId ?? ''} onChange={(e) => setData({ ...data, etablissementId: e.target.value })}>
              <option value="">{t('pl_choose')}</option>
              {etabs?.map((x) => <option key={x.id} value={x.id}>{lang === 'ar' || !x.nomFr ? x.nomAr : x.nomFr} — {x.associationNom}</option>)}
            </select></label>
          )}
          </Fragment>
        ))}
        {def.files && room > 0 && (
          <div className="full"><span className="lbl">{t('sv_files')}</span>
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center', marginTop: 6 }}>
              <label className="btn sm" style={{ cursor: 'pointer' }}><Icon name="download" size={14} />{t('sv_choose')}
                <input type="file" hidden multiple accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png" onChange={(e) => { pick(e.target.files); e.target.value = ''; }} />
              </label>
              {pending.map((f, i) => <span key={i} className="pill cat">{f.name} · {fmtSize(f.size)}<button type="button" className="linkbtn" onClick={() => setPending(pending.filter((_, k) => k !== i))}>×</button></span>)}
            </div>
            <p className="hint">{t('sv_fileHint')}</p>
          </div>
        )}
      </div>
      {error && <div className="alert bad" role="alert" style={{ marginTop: 10 }}>{error}</div>}
      <div className="actions" style={{ marginTop: 14 }}>
        <button className="btn primary" type="button" disabled={busy} onClick={save}><Icon name="check" size={16} />{t('save')}</button>
        <button className="btn" type="button" onClick={onClose}>{t('cancel')}</button>
      </div>
    </Modal>
  );
}
