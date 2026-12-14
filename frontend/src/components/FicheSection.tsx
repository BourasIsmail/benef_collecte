'use client';
import { useI18n } from '@/lib/i18n';
import { Icon } from '@/lib/icons';
import { HANDICAP_DETAILS, BESOINS, BESOINS_PAR_SITUATION, DIPLOMES, NATURES_SOUTIEN, TYPES_ORPHELIN, Fiche, HANDICAP_DEGRES, HANDICAP_TYPES, NIVEAUX, optLabel, SITUATIONS, SOCIAL } from '@/lib/fiche';
import { todayIso } from '@/lib/util';

const Req = () => <span className="req" aria-hidden="true">*</span>;

export function FicheSection({ value: f, onChange, errors }: { value: Fiche; onChange: (f: Fiche) => void; errors: Record<string, string> }) {
  const { t, lang } = useI18n();
  const set = <K extends keyof Fiche>(k: K, v: Fiche[K]) => onChange({ ...f, [k]: v });
  const yesNo = (k: keyof Fiche, label: string, required = false) => (
    <label><span>{label}{required && <Req />}</span>
      <div className="seg" role="radiogroup" aria-required={required}>
        <label><input type="radio" name={'fi_' + k} checked={f[k] === true} onChange={() => set(k, true as never)} required={required} />{t('fi_yes')}</label>
        <label><input type="radio" name={'fi_' + k} checked={f[k] === false} onChange={() => set(k, false as never)} />{t('fi_no')}</label>
      </div>
      {errors[k] && <span className="fielderr">{errors[k]}</span>}
    </label>
  );
  const select = (k: keyof Fiche, label: string, opts: { v: string; fr: string; ar: string }[], required = false, onPick?: (v: string) => void) => (
    <label><span>{label}{required && <Req />}</span>
      <select required={required} value={f[k] as string} onChange={(e) => (onPick ? onPick(e.target.value) : set(k, e.target.value as never))}>
        <option value="">{t('fi_choose')}</option>
        {opts.map((o) => <option key={o.v} value={o.v}>{optLabel(lang, o)}</option>)}
      </select>
    </label>
  );
  const checks = (k: 'diplomes' | 'besoins' | 'natureSoutien', label: string, opts: { v: string; fr: string; ar: string }[]) => (
    <div className="full"><span className="lbl">{label}{k === 'natureSoutien' && <Req />}</span>
      <div className="checks">
        {opts.map((o) => (
          <label className="cb" key={o.v}>
            <input type="checkbox" checked={f[k].includes(o.v)} onChange={(e) => set(k, (e.target.checked ? [...f[k], o.v] : f[k].filter((x) => x !== o.v)) as never)} />
            <span>{optLabel(lang, o)}</span>
          </label>
        ))}
      </div>
    </div>
  );
  return (
    <div>
      <div className="head" style={{ marginBottom: 10 }}><h2>{t('fi_title')}</h2></div>
      <div className="fields">
        <div className="sect"><Icon name="user" size={16} />{t('fi_s_admin')}</div>
        <label><span>{t('fi_lieu')}</span><input type="text" maxLength={120} value={f.lieuNaissance} onChange={(e) => set('lieuNaissance', e.target.value)} /></label>
        <label><span>{t('fi_adhesion')}<Req /></span><input type="date" required min="1900-01-01" max={todayIso()} value={f.dateAdhesion} onChange={(e) => set('dateAdhesion', e.target.value)} />{errors.dateAdhesion && <span className="fielderr">{errors.dateAdhesion}</span>}</label>

        <div className="sect"><Icon name="alert" size={16} />{t('fi_s_status')}</div>
        {yesNo('rnp', t('fi_rnp'))}
        {yesNo('rsu', t('fi_rsu'))}
        {select('situationSociale', t('fi_social'), SOCIAL, true)}
        {f.situationSociale === 'ABANDONNE' && yesNo('jugementAbandon', t('fi_jugement'), true)}
        {f.situationSociale === 'ORPHELIN' && select('typeOrphelin', t('fi_orphelin'), TYPES_ORPHELIN, true)}
        {yesNo('liensFamiliaux', t('fi_liens'))}
        {yesNo('handicap', t('fi_handicap'))}
        {f.handicap === true && <>
          {select('handicapType', t('fi_hType'), HANDICAP_TYPES, true, (v) => onChange({ ...f, handicapType: v, handicapDetails: '' }))}
          {select('handicapDegre', t('fi_hDegre'), HANDICAP_DEGRES, true)}
          {HANDICAP_DETAILS[f.handicapType]
            ? select('handicapDetails', t('fi_hDetails'), HANDICAP_DETAILS[f.handicapType])
            : <label className="full"><span>{t('fi_hDetails')}</span><input type="text" maxLength={200} value={f.handicapDetails} onChange={(e) => set('handicapDetails', e.target.value)} /></label>}
        </>}

        <div className="sect"><Icon name="bolt" size={16} />{t('fi_s_study')}</div>
        {select('niveauScolaire', t('fi_niveau'), NIVEAUX)}
        {yesNo('poursuitEtudes', t('fi_poursuit'))}
        {checks('diplomes', t('fi_diplomes'), DIPLOMES)}
        <div className="full">{select('situationBeneficiaire', t('fi_situation'), SITUATIONS, true, (v) => onChange({ ...f, situationBeneficiaire: v, besoins: f.besoins.filter((b) => (BESOINS_PAR_SITUATION[v] ?? []).includes(b)) }))}</div>
        {BESOINS_PAR_SITUATION[f.situationBeneficiaire] && checks('besoins', `${t('fi_besoins')} (${optLabel(lang, SITUATIONS.find((s) => s.v === f.situationBeneficiaire)!)})`,
          BESOINS_PAR_SITUATION[f.situationBeneficiaire].map((v) => BESOINS.find((b) => b.v === v)!))}

        <div className="sect"><Icon name="check" size={16} />{t('fi_s_insert')}</div>
        {yesNo('serviceMilitaire', t('fi_militaire'))}
        {yesNo('antecedentsJudiciaires', t('fi_judiciaire'))}
        {yesNo('soutienInsertion', t('fi_soutien'))}
        {f.soutienInsertion === true && checks('natureSoutien', t('fi_nature'), NATURES_SOUTIEN)}
        <label className="full"><span>{t('fi_propositions')}</span><textarea rows={3} maxLength={2000} value={f.propositionsEquipe} onChange={(e) => set('propositionsEquipe', e.target.value)} /></label>

        <div className="sect"><Icon name="asso" size={16} />{t('fi_s_exit')}</div>
        {yesNo('sortiRetour', t('fi_retour'))}
        <label><span>{t('fi_dateSortie')}</span><input type="date" min="1900-01-01" max={todayIso()} value={f.dateSortie} onChange={(e) => set('dateSortie', e.target.value)} />
          <span className="hint">{t('fi_dateSortieHint')}</span>{errors.dateSortie && <span className="fielderr">{errors.dateSortie}</span>}</label>
        <label className="full"><span>{t('fi_demande')}</span><textarea rows={3} maxLength={2000} value={f.demandeAvantSortie} onChange={(e) => set('demandeAvantSortie', e.target.value)} /></label>
      </div>
    </div>
  );
}
