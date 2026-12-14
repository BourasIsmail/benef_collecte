'use client';
import Link from 'next/link';
import { useEffect, useState } from 'react';
import { Anomaly, AnomalyReport, api, ApiError } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { useI18n } from '@/lib/i18n';
import { Icon } from '@/lib/icons';
import { Pager } from '@/components/Pager';
import { usePaged } from '@/lib/paging';
import { canWrite, normText } from '@/lib/util';

export default function AnomaliesPage() {
  const { me } = useAuth();
  const { t, lang, err } = useI18n();
  const [rep, setRep] = useState<AnomalyReport | null>(null);
  const [error, setError] = useState('');
  const [q, setQ] = useState('');
  const [field, setField] = useState('');

  useEffect(() => { api<AnomalyReport>('/anomalies?limit=5000').then(setRep).catch((e) => setError(err(e instanceof ApiError ? e.code : 'INTERNAL'))); }, [err]);

  const shown: Anomaly[] | null = rep ? rep.items.filter((b) => (!field || b.missing.includes(field))
    && (!q || normText(`${b.nomFr} ${b.prenomFr} ${b.nomAr} ${b.prenomAr} ${b.etablissementNom} ${b.associationNom}`).includes(normText(q)))) : null;
  const pg = usePaged(shown, [q, field].join('|'));
  if (!me || !rep || !shown) return error ? <div className="alert bad" role="alert">{error}</div> : <div className="center"><div className="spinner" /></div>;
  return (
    <>
      <div className="top"><div><h1>{t('ano_title')}</h1><p className="sub">{t('ano_sub')}</p></div><Link className="btn" href="/dashboard">{t('ano_back')}</Link></div>
      <div className="card">
        <div className="filters">
          <div className="field"><Icon name="search" /><input type="text" placeholder={t('searchPh')} value={q} onChange={(e) => setQ(e.target.value)} aria-label={t('searchPh')} /></div>
          <select value={field} onChange={(e) => setField(e.target.value)} aria-label={t('ano_field')}>
            <option value="">{t('ano_field')} : {t('all')}</option>
            {rep.byField.map((f) => <option key={f.field} value={f.field}>{t('ano_f_' + f.field)} ({f.count})</option>)}
          </select>
          {(q || field) && <button className="linkbtn" type="button" onClick={() => { setQ(''); setField(''); }}>{t('resetFilters')}</button>}
        </div>
        {rep.total === 0 && <p className="muted" style={{ marginTop: 12 }}>{t('ano_none')}</p>}
        <div className="tablewrap">
          <table>
            <thead><tr><th>{t('colName')}</th><th>{t('colEtablissement')}</th><th>{t('colProvince')}</th><th>{t('ano_missing')}</th><th /></tr></thead>
            <tbody>
              {pg.rows?.map((b) => (
                <tr key={b.id}>
                  <td><b>{b.nomFr} {b.prenomFr}</b><br /><span className="ar muted">{b.nomAr} {b.prenomAr}</span></td>
                  <td><span className="ar">{b.etablissementNom}</span><br /><small className="ar muted">{b.associationNom}</small></td>
                  <td>{lang === 'ar' ? b.provinceNomAr || b.provinceNomFr : b.provinceNomFr}</td>
                  <td><div className="row-actions">{b.missing.map((m) => <span key={m} className="pill warn">{t('ano_f_' + m)}</span>)}</div></td>
                  <td>{canWrite(me) && <Link className="btn sm" href={'/beneficiaries/' + b.id}>{t('ano_fix')}</Link>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <Pager total={pg.total} page={pg.page} size={pg.size} onPage={pg.setPage} onSize={pg.setSize} />
      </div>
    </>
  );
}
