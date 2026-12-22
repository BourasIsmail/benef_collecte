'use client';
import { useCallback, useEffect, useState } from 'react';
import { api, ApiError } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { useI18n } from '@/lib/i18n';
import { Icon } from '@/lib/icons';
import { useToast } from '@/lib/toast';
import { DIFFICULTES, COUVERTURES, FAMILIALES, NATIONALITES, Opt, SCOLAIRES } from '@/lib/ficheCape';
import { canWrite, fmtDate } from '@/lib/util';

interface Item {
  entryId: number; beneficiaryId: number; nomFr: string; prenomFr: string; nomAr?: string; prenomAr?: string; dateNaissance: string; sexe: string;
  fromEtablissementNom?: string; toEtablissementNom: string; dateOrientation?: string; motif?: string; statut: string; dateDecision?: string; decisionPar?: string;
  ficheCape?: Record<string, string> | null;
}
type Filter = 'EN_ATTENTE' | 'REJOINT' | 'NON_REJOINT';

/** Orientations received: the account of the receiving établissement sees the fiche of the beneficiary and says whether he joined. */
export default function OrientationsPage() {
  const { me } = useAuth();
  const { t, lang, err } = useI18n();
  const toast = useToast();
  const [filter, setFilter] = useState<Filter>('EN_ATTENTE');
  const [items, setItems] = useState<Item[] | null>(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState<number | null>(null);
  const write = !!me && canWrite(me);
  const load = useCallback(() => { setItems(null); api<Item[]>(`/orientations?statut=${filter}`).then(setItems).catch((e) => setError(err(e instanceof ApiError ? e.code : 'INTERNAL'))); }, [filter, err]);
  useEffect(() => { load(); }, [load]);
  const diffLabels = (v?: string, autre?: string) => (v || '').split(',').filter(Boolean).map((c) => (c === 'AUTRE' && autre ? autre : lab(DIFFICULTES, c))).join(' ، ');
  const lab = (list: Opt[], v?: string) => { const o = list.find((x) => x.v === v); return o ? (lang === 'ar' ? o.ar : o.fr) : v ?? ''; };

  async function decide(i: Item, joined: boolean) {
    if (!window.confirm(t(joined ? 'or_confirmJoined' : 'or_confirmNot'))) return;
    setBusy(i.entryId); setError('');
    try { await api(`/orientations/${i.entryId}/decision`, { method: 'POST', body: { joined } }); toast(t(joined ? 'or_doneJoined' : 'or_doneNot')); window.dispatchEvent(new Event('orientations-changed')); load(); }
    catch (e) { setError(err(e instanceof ApiError ? e.code : 'INTERNAL')); } finally { setBusy(null); }
  }

  return (
    <>
      <div className="top"><div><h1>{t('or_title')}</h1><p className="sub">{t('or_sub')}</p></div></div>
      <div className="tabs" role="tablist">
        {(['EN_ATTENTE', 'REJOINT', 'NON_REJOINT'] as Filter[]).map((f) => (
          <button key={f} type="button" role="tab" aria-selected={f === filter} onClick={() => setFilter(f)}>{t('or_f_' + f)}</button>
        ))}
      </div>
      {error && <div className="alert bad" role="alert" style={{ marginBottom: 12 }}>{error}</div>}
      {!items && <div className="idle"><div className="spinner" /></div>}
      {items && items.length === 0 && <div className="card"><p className="muted">{t('or_empty')}</p></div>}
      <div style={{ display: 'grid', gap: 14 }}>
        {items?.map((i) => (
          <div className="card" key={i.entryId}>
            <div className="head">
              <h2>{i.nomFr} {i.prenomFr} <span className="ar muted" style={{ fontSize: 14 }}>{i.nomAr} {i.prenomAr}</span></h2>
              <span className="pill cat">{fmtDate(i.dateNaissance)} · {i.sexe}</span>
            </div>
            <p className="muted" style={{ margin: '0 0 10px' }}>
              {t('sv_orientedBy')} <b className="ar">{i.fromEtablissementNom}</b> → <b className="ar">{i.toEtablissementNom}</b>
              {i.dateOrientation ? ` · ${fmtDate(i.dateOrientation)}` : ''}{i.decisionPar ? ` · ${fmtDate(i.dateDecision)} ${t('sv_by')} ${i.decisionPar}` : ''}
            </p>
            {i.motif && <p style={{ whiteSpace: 'pre-wrap' }}><span className="muted">{t('or_motif')} : </span>{i.motif}</p>}
            {i.ficheCape && (
              <dl style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill,minmax(min(100%,230px),1fr))', gap: '10px 18px', margin: '0 0 12px' }}>
                {([
                  ['nationalite', lab(NATIONALITES, i.ficheCape.nationalite)], ['dateAccueil', fmtDate(i.ficheCape.dateAccueil)],
                  ['situationDifficulte', diffLabels(i.ficheCape.situationDifficulte, i.ficheCape.situationDifficulteAutre)],
                  ['situationScolaire', lab(SCOLAIRES, i.ficheCape.situationScolaire)], ['situationFamiliale', lab(FAMILIALES, i.ficheCape.situationFamiliale)],
                  ['couvertureSociale', lab(COUVERTURES, i.ficheCape.couvertureSociale)], ['descriptionPhysique', i.ficheCape.descriptionPhysique],
                ] as [string, string | undefined][]).filter(([, v]) => v).map(([k, v]) => (
                  <div key={k}><dt className="muted" style={{ fontSize: 12 }}>{t('cp_' + k)}</dt><dd style={{ margin: 0, whiteSpace: 'pre-wrap' }}>{v}</dd></div>
                ))}
              </dl>
            )}
            {i.statut === 'EN_ATTENTE' && write && (
              <div className="actions" style={{ marginTop: 0 }}>
                <button className="btn primary" type="button" disabled={busy === i.entryId} onClick={() => decide(i, true)}><Icon name="check" size={16} />{t('or_joined')}</button>
                <button className="btn" type="button" disabled={busy === i.entryId} onClick={() => decide(i, false)}>{t('or_notJoined')}</button>
              </div>
            )}
          </div>
        ))}
      </div>
    </>
  );
}
