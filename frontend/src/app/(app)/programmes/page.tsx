'use client';
import { FormEvent, useCallback, useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { api, ApiError, Programme, Prestation, RefData } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { useI18n } from '@/lib/i18n';
import { Icon } from '@/lib/icons';
import { Modal } from '@/components/Modal';
import { useToast } from '@/lib/toast';
import { manageCatalog, pick } from '@/lib/util';

type Dlg = { kind: 'prog'; p: Programme | null } | { kind: 'prest'; programme: Programme; r: Prestation | null } | null;

/** ADMIN: catalogue of programmes (per category) and prestations (per programme). */
export default function ProgrammesPage() {
  const { me } = useAuth();
  const { t, lang, err } = useI18n();
  const toast = useToast();
  const router = useRouter();
  const [ref, setRef] = useState<RefData | null>(null);
  const [cat, setCat] = useState('');
  const [list, setList] = useState<Programme[] | null>(null);
  const [dlg, setDlg] = useState<Dlg>(null);
  const [error, setError] = useState('');
  const fail = useCallback((e: unknown) => setError(err(e instanceof ApiError ? e.code : 'INTERNAL')), [err]);

  useEffect(() => { if (me && !manageCatalog(me)) router.replace('/dashboard'); }, [me, router]);
  useEffect(() => { api<RefData>('/ref').then(setRef); }, []);
  const load = useCallback(() => {
    api<Programme[]>('/programmes?includeInactive=true' + (cat ? '&categoryId=' + cat : '')).then(setList).catch(fail);
  }, [cat, fail]);
  useEffect(load, [load]);

  async function remove(url: string) {
    if (!window.confirm(t('prog_confirmDelete'))) return;
    try { await api(url, { method: 'DELETE' }); setError(''); load(); } catch (e) { fail(e); }
  }
  if (!me || !ref) return <div className="center"><div className="spinner" /></div>;
  const byCat = ref.categories.filter((c) => !cat || String(c.id) === cat);

  return (
    <>
      <div className="top">
        <div><h1>{t('prog_title')}</h1><p className="sub">{t('prog_sub')}</p></div>
        <button className="btn primary" type="button" onClick={() => setDlg({ kind: 'prog', p: null })}><Icon name="form" size={16} />{t('prog_add')}</button>
      </div>
      <div className="card">
        <div className="filters">
          <select value={cat} onChange={(e) => setCat(e.target.value)} aria-label={t('allCategories')}>
            <option value="">{t('allCategories')}</option>
            {ref.categories.map((c) => <option key={c.id} value={c.id}>{pick(lang, c)}</option>)}
          </select>
        </div>
        {error && <div className="alert bad" style={{ marginTop: 12 }} role="alert">{error}</div>}
        {!list && <div className="idle"><div className="spinner" /></div>}
        {list && byCat.map((c) => {
          const progs = list.filter((p) => p.categoryId === c.id);
          return (
            <section key={c.id} style={{ marginTop: 18 }}>
              <h2 style={{ fontSize: 15, margin: '0 0 8px' }}>{pick(lang, c)}</h2>
              {progs.length === 0 && <p className="muted">{t('prog_none')}</p>}
              <div style={{ display: 'grid', gap: 10 }}>
                {progs.map((p) => (
                  <div className="chk" key={p.id} style={{ background: 'var(--bg)' }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
                      <b style={{ color: 'var(--ink)' }}>{pick(lang, p)}{!p.actif && <span className="pill off" style={{ marginInlineStart: 8 }}>{t('prog_inactive')}</span>}</b>
                      <div className="row-actions">
                        <button className="btn sm" type="button" onClick={() => setDlg({ kind: 'prest', programme: p, r: null })}><Icon name="form" size={14} />{t('prest_add')}</button>
                        <button className="btn sm" type="button" onClick={() => setDlg({ kind: 'prog', p })}><Icon name="edit" size={14} />{t('edit')}</button>
                        <button className="btn sm danger" type="button" onClick={() => remove('/programmes/' + p.id)}><Icon name="trash" size={14} />{t('delete')}</button>
                      </div>
                    </div>
                    {p.prestations.length === 0 && <span className="muted" style={{ fontSize: 13 }}>{t('prog_noPrest')}</span>}
                    <ul style={{ margin: 0, paddingInlineStart: 18, display: 'grid', gap: 4 }}>
                      {p.prestations.map((r) => (
                        <li key={r.id}>
                          {pick(lang, r)}{!r.actif && <span className="pill off" style={{ marginInlineStart: 8 }}>{t('prog_inactive')}</span>}
                          <button className="linkbtn" type="button" style={{ marginInlineStart: 10 }} onClick={() => setDlg({ kind: 'prest', programme: p, r })}>{t('edit')}</button>
                          <button className="linkbtn" type="button" style={{ marginInlineStart: 8 }} onClick={() => remove('/prestations/' + r.id)}>{t('delete')}</button>
                        </li>
                      ))}
                    </ul>
                  </div>
                ))}
              </div>
            </section>
          );
        })}
      </div>
      {dlg && <NameDialog dlg={dlg} ref_={ref} defaultCat={cat} onClose={() => setDlg(null)} onSaved={() => { setDlg(null); toast(t('etabSaved')); load(); }} />}
    </>
  );
}

function NameDialog({ dlg, ref_, defaultCat, onClose, onSaved }: { dlg: NonNullable<Dlg>; ref_: RefData; defaultCat: string; onClose: () => void; onSaved: () => void }) {
  const { t, lang, err } = useI18n();
  const cur = dlg.kind === 'prog' ? dlg.p : dlg.r;
  const [fr, setFr] = useState(cur?.nomFr ?? '');
  const [ar, setAr] = useState(cur?.nomAr ?? '');
  const [actif, setActif] = useState(cur?.actif ?? true);
  const [catId, setCatId] = useState(dlg.kind === 'prog' && dlg.p ? String(dlg.p.categoryId) : defaultCat);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(ev: FormEvent) {
    ev.preventDefault();
    setBusy(true); setError('');
    try {
      if (dlg.kind === 'prog') {
        if (dlg.p) await api('/programmes/' + dlg.p.id, { method: 'PUT', body: { nomFr: fr, nomAr: ar, actif } });
        else await api('/programmes', { method: 'POST', body: { categoryId: Number(catId) || null, nomFr: fr, nomAr: ar } });
      } else if (dlg.r) await api('/prestations/' + dlg.r.id, { method: 'PUT', body: { nomFr: fr, nomAr: ar, actif } });
      else await api('/prestations', { method: 'POST', body: { programmeId: dlg.programme.id, nomFr: fr, nomAr: ar } });
      onSaved();
    } catch (e) { setError(err(e instanceof ApiError ? e.code : 'INTERNAL')); } finally { setBusy(false); }
  }
  const title = dlg.kind === 'prog' ? t(dlg.p ? 'prog_edit' : 'prog_add') : t(dlg.r ? 'prest_edit' : 'prest_add');
  return (
    <Modal title={title} onClose={onClose}>
      <form onSubmit={submit} style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
        {dlg.kind === 'prog' && !dlg.p && (
          <label><span>{t('prog_category')}<span className="req" aria-hidden="true">*</span></span>
            <select required value={catId} onChange={(e) => setCatId(e.target.value)}>
              <option value="">—</option>
              {ref_.categories.map((c) => <option key={c.id} value={c.id}>{pick(lang, c)}</option>)}
            </select></label>
        )}
        {dlg.kind === 'prest' && <p className="muted" style={{ margin: 0 }}>{pick(lang, dlg.programme)}</p>}
        <label><span>{t('prog_nameFr')}<span className="req" aria-hidden="true">*</span></span><input type="text" required maxLength={255} value={fr} onChange={(e) => setFr(e.target.value)} /></label>
        <label><span>{t('prog_nameAr')}<span className="req" aria-hidden="true">*</span></span><input type="text" dir="rtl" required maxLength={255} value={ar} onChange={(e) => setAr(e.target.value)} /></label>
        {cur && <label className="check-row"><input type="checkbox" checked={actif} onChange={(e) => setActif(e.target.checked)} />{t('prog_active')}</label>}
        {error && <div className="alert bad" role="alert">{error}</div>}
        <div className="actions" style={{ marginTop: 0 }}>
          <button className="btn" type="button" onClick={onClose}>{t('cancel')}</button>
          <button className="btn primary" type="submit" disabled={busy}>{t('save')}</button>
        </div>
      </form>
    </Modal>
  );
}
