'use client';
import Link from 'next/link';
import { useEffect, useState } from 'react';
import { AnomalyReport, api, Count, Stats } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { useI18n } from '@/lib/i18n';
import { Icon } from '@/lib/icons';
import { canWrite, initials, isProvince } from '@/lib/util';

function Bars({ items, color, lang, cols }: { items: Count[]; color: string; lang: string; cols?: boolean }) {
  const max = Math.max(1, ...items.map((i) => i.count));
  return (
    <div className={cols ? 'bars cols' : 'bars'}>
      {items.map((i, k) => {
        const label = lang === 'ar' ? i.labelAr || i.label : i.label;
        return (
          <div className="bar" key={k}>
            <span className="n" title={label}>{label}</span>
            <span className="t"><i style={{ width: `${(i.count / max) * 100}%`, background: color }} /></span>
            <span className="c">{i.count}</span>
          </div>
        );
      })}
    </div>
  );
}

export default function Dashboard() {
  const { me } = useAuth();
  const { t, lang } = useI18n();
  const [s, setS] = useState<Stats | null>(null);
  const [ano, setAno] = useState<AnomalyReport | null>(null);
  useEffect(() => { api<Stats>('/stats').then(setS).catch(() => {}); api<AnomalyReport>('/anomalies?limit=8').then(setAno).catch(() => {}); }, []);
  if (!me || !s) return <div className="center"><div className="spinner" /></div>;

  const gp = s.total ? Math.round((s.girls / s.total) * 100) : 0;
  const multiProvince = s.provinces > 1;
  const provItems = s.byProvince.slice(0, 12);
  const lowItems = s.byProvince.slice(-30).reverse();
  const kpi = (chip: string, icon: string, v: string | number, l: string) => (
    <div className="card kpi"><span className={`chip ${chip}`}><Icon name={icon} size={22} /></span><div><div className="v">{v}</div><div className="l">{l}</div></div></div>
  );

  return (
    <>
      <div className="hero">
        <div><h1>{t('hello')}</h1><p>{t('helloSub')}</p></div>
        {canWrite(me)
          ? <Link className="btn hero-btn" href="/beneficiaries/new"><Icon name="form" />{t('cta')}</Link>
          : <span className="pill" style={{ background: 'rgba(255,255,255,.2)', color: '#fff', position: 'relative', zIndex: 1 }}><Icon name="eye" size={14} />{t('readonly')}</span>}
      </div>
      {isProvince(me) && !me.entryOpen && <div className="alert bad" role="status">{t('entryBanner')}</div>}
      <div className="grid g4">
        {kpi('c-brand', 'list', s.total, t('kpi_b'))}
        {kpi('c-brand', 'asso', s.associations, t('kpi_a'))}
        {kpi('c-brand', 'etab', s.etablissements, t('kpi_e'))}
        {kpi('c-pink', 'heart', s.total ? gp + '%' : '–', t('kpi_f'))}
      </div>
      <div className="grid g21">
        <div className="card">
          <div className="head"><h2>{t('sexSplit')}</h2></div>
          <div className="donutrow">
            <div className="donut" role="img" aria-label={`${t('girls')} ${s.girls}, ${t('boys')} ${s.boys}`}
              style={{ background: s.total ? `conic-gradient(var(--pink) 0 ${gp}%, var(--sky) ${gp}% 100%)` : 'var(--line)' }}>
              <div><b>{s.total}</b><span>{t('total')}</span></div>
            </div>
            <div className="legend">
              <div className="it"><i className="dot" style={{ background: 'var(--pink)' }} /><div><b>{s.girls}</b><span>{t('girls')} · {gp}%</span></div></div>
              <div className="it"><i className="dot" style={{ background: 'var(--sky)' }} /><div><b>{s.boys}</b><span>{t('boys')} · {s.total ? 100 - gp : 0}%</span></div></div>
            </div>
          </div>
        </div>
        <div className="card"><div className="head"><h2>{t('ageBands')}</h2></div><Bars items={s.ageBands.map((a) => ({ ...a, label: `${a.label} ${t('ageYears')}`, labelAr: `${a.label} ${t('ageYears')}` }))} color="var(--sun)" lang={lang} /></div>
        <div className="card"><div className="head"><h2>{t('benefByCategory')}</h2></div><Bars items={s.beneficiariesByCategory} color="var(--brand)" lang={lang} /></div>
      </div>
      <div className="grid g21">
        <div className="card">
          <div className="head"><h2>{multiProvince ? t('byProvince') : t('byEtablissement')}</h2>{multiProvince && s.byProvince.length > provItems.length && <span>+{s.byProvince.length - provItems.length} {t('moreProvinces')}</span>}</div>
          <Bars items={multiProvince ? provItems : s.byEtablissement} color="var(--brand)" lang={lang} />
        </div>
        <div className="card"><div className="head"><h2>{t('byCategory')}</h2></div><Bars items={s.etablissementsByCategory} color="var(--brand2)" lang={lang} /></div>
        <div className="card">
          <div className="head"><h2>{t('latest')}</h2></div>
          <div className="feed">
            {s.latest.map((b) => (
              <div className="row" key={b.id}>
                <span className={`av ${b.sexe}`}>{initials(b)}</span>
                <div><b>{b.prenomFr} {b.nomFr}</b><small>{b.etablissementNom}</small></div>
              </div>
            ))}
            {s.latest.length === 0 && <span className="muted">{t('empty')}</span>}
          </div>
        </div>
      </div>
      {ano && (
        <div className="card">
          <div className="head">
            <h2>{t('ano_title')}</h2>
            {ano.total > 0 ? <span className="pill warn">{ano.total} {t('ano_of')} {ano.checked}</span> : <span className="pill ok">{ano.checked}</span>}
          </div>
          {ano.total === 0 ? <p className="muted">{t('ano_none')}</p> : (
            <>
              <Bars items={ano.byField.map((f) => ({ label: t('ano_f_' + f.field), labelAr: t('ano_f_' + f.field), count: f.count }))} color="var(--bad, #d6322f)" lang={lang} />
              <div className="feed" style={{ marginTop: 14 }}>
                {ano.items.map((b) => (
                  <div className="row" key={b.id}>
                    <span className="av">{initials(b)}</span>
                    <div><b>{b.prenomFr} {b.nomFr}</b><small>{b.etablissementNom} · {lang === 'ar' ? b.provinceNomAr || b.provinceNomFr : b.provinceNomFr}</small>
                      <small>{b.missing.map((m) => t('ano_f_' + m)).join(' · ')}</small></div>
                    {canWrite(me) && <Link className="btn sm" href={'/beneficiaries/' + b.id}>{t('ano_fix')}</Link>}
                  </div>
                ))}
              </div>
              <div style={{ marginTop: 12 }}><Link className="linkbtn" href="/anomalies">{t('ano_all')} ({ano.total}) →</Link></div>
            </>
          )}
        </div>
      )}
      {multiProvince && (
        <div className="card">
          <div className="head"><h2>{t('byProvinceLowest')}</h2><span>{lowItems.length}</span></div>
          <Bars items={lowItems} color="var(--sun)" lang={lang} cols />
        </div>
      )}
    </>
  );
}
