'use client';
import { useEffect, useState } from 'react';
import { api } from '@/lib/api';
import { useI18n } from '@/lib/i18n';
import { fmtDate } from '@/lib/util';
import * as ficheCape from '@/lib/ficheCape';
import * as fiche from '@/lib/fiche';

export interface Assignment {
  id: number; etablissementId: number; etablissementNom: string; associationNom: string; provinceNomFr: string; provinceNomAr: string;
  categoryNomFr?: string; categoryNomAr?: string; categoryCode?: string; startDate: string; endDate?: string; fiche?: Record<string, unknown> | null;
}

type Opt = { v: string; fr: string; ar: string };
const all: unknown[] = [...Object.values(ficheCape), ...Object.values(fiche)];
const OPTS: Opt[] = all.flatMap((x) => (Array.isArray(x) ? (x as unknown[]) : [])).filter((o): o is Opt => !!o && typeof o === 'object' && 'v' in (o as object) && 'fr' in (o as object));

/** Where the beneficiary has been: current stay first, then the previous ones with the fiche as it was when they left. */
export function AssignmentHistory({ beneficiaryId }: { beneficiaryId: number }) {
  const { t, lang } = useI18n();
  const [rows, setRows] = useState<Assignment[] | null>(null);
  useEffect(() => { api<Assignment[]>(`/beneficiaries/${beneficiaryId}/history`).then(setRows).catch(() => setRows([])); }, [beneficiaryId]);
  if (!rows || rows.length === 0) return null;
  const label = (k: string) => { const l = t(('cp_' + k) as never); return l === 'cp_' + k ? k.replace(/([A-Z])/g, ' $1').replace(/^./, (c) => c.toUpperCase()) : l; };
  const value = (v: unknown): string => {
    if (v === true) return t('yes');
    if (v === false) return t('no');
    if (Array.isArray(v)) return v.map(value).join(', ');
    const s = String(v);
    const o = OPTS.find((x) => x.v === s);
    if (o) return lang === 'ar' ? o.ar : o.fr;
    return /^\d{4}-\d{2}-\d{2}$/.test(s) ? fmtDate(s) : s;
  };
  return (
    <div className="card" style={{ marginTop: 16 }}>
      <div className="head"><h2>{t('hist_title')}</h2></div>
      <div style={{ display: 'grid', gap: 10 }}>
        {rows.map((a) => (
          <div className="chk" key={a.id} style={{ background: 'var(--bg)' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', gap: 8, flexWrap: 'wrap' }}>
              <b className="ar">{a.etablissementNom}</b>
              <span className="muted" style={{ fontSize: 12.5 }}>{fmtDate(a.startDate)} → {a.endDate ? fmtDate(a.endDate) : t('hist_current')}</span>
            </div>
            <span className="muted" style={{ fontSize: 12.5 }}>{a.associationNom} · {lang === 'ar' ? a.provinceNomAr : a.provinceNomFr} · {lang === 'ar' ? a.categoryNomAr : a.categoryNomFr}</span>
            {a.fiche && (
              <details>
                <summary>{t('hist_fiche')}</summary>
                <dl style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill,minmax(min(100%,230px),1fr))', gap: '8px 18px', margin: '8px 0 0' }}>
                  {Object.entries(a.fiche).filter(([, v]) => v !== null && v !== '' && !(Array.isArray(v) && v.length === 0)).map(([k, v]) => (
                    <div key={k}><dt className="muted" style={{ fontSize: 12 }}>{label(k)}</dt><dd style={{ margin: 0, whiteSpace: 'pre-wrap' }}>{value(v)}</dd></div>
                  ))}
                </dl>
              </details>
            )}
          </div>
        ))}
      </div>
    </div>
  );
}
