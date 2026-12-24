'use client';
import { useI18n } from '@/lib/i18n';
import { Icon } from '@/lib/icons';
import { capeLabel, COMPORTEMENTS, COUVERTURES, DIFFICULTES, HANDICAPS, FAMILIALES, FicheCape, NATIONALITES, OUI_NON, Opt, PROFESSIONNELLES, PSYCHIQUES, REVENUS, SCOLAIRES, TYPES_PIECE } from '@/lib/ficheCape';
import { todayIso } from '@/lib/util';

const Req = () => <span className="req" aria-hidden="true">*</span>;

/** CAPE fiche. The identity document number is shared with the main form: a CIN goes to the (unique) `cin` field. */
export function FicheCapeSection({ value: f, onChange, errors, cin, onCin }: {
  value: FicheCape; onChange: (f: FicheCape) => void; errors: Record<string, string>; cin: string; onCin: (v: string) => void;
}) {
  const { t, lang } = useI18n();
  const set = <K extends keyof FicheCape>(k: K, v: FicheCape[K]) => onChange({ ...f, [k]: v });
  const err = (k: string) => errors[k] && <span className="fielderr">{errors[k]}</span>;
  const text = (k: keyof FicheCape, required = false, max = 120, cls = '') => (
    <label className={cls}><span>{t('cp_' + k)}{required && <Req />}</span>
      <input type="text" required={required} maxLength={max} value={f[k] as string} onChange={(e) => set(k, e.target.value as never)} />{err(k)}</label>
  );
  const area = (k: keyof FicheCape, required = false, max = 4000) => (
    <label className="full"><span>{t('cp_' + k)}{required && <Req />}</span>
      <textarea rows={3} required={required} maxLength={max} value={f[k] as string} onChange={(e) => set(k, e.target.value as never)} />{err(k)}</label>
  );
  const date = (k: keyof FicheCape, required = false) => (
    <label><span>{t('cp_' + k)}{required && <Req />}</span>
      <input type="date" required={required} min="1900-01-01" max={todayIso()} value={f[k] as string} onChange={(e) => set(k, e.target.value as never)} />{err(k)}</label>
  );
  const select = (k: keyof FicheCape, opts: Opt[], required = false) => (
    <label><span>{t('cp_' + k)}{required && <Req />}</span>
      <select required={required} value={f[k] as string} onChange={(e) => set(k, e.target.value as never)}>
        <option value="">{t('fi_choose')}</option>
        {opts.map((o) => <option key={o.v} value={o.v}>{capeLabel(lang, o)}</option>)}
      </select>{err(k)}</label>
  );
  const difficultes = f.situationDifficulte ? f.situationDifficulte.split(',').filter(Boolean) : [];
  const toggleDifficulte = (v: string) => {
    const next = difficultes.includes(v) ? difficultes.filter((x) => x !== v) : [...difficultes, v];
    set('situationDifficulte', DIFFICULTES.map((o) => o.v).filter((x) => next.includes(x)).join(',') as never);
  };
  const pieceWithNumber = f.typePiece !== '' && f.typePiece !== 'SANS';
  return (
    <div>
      <div className="head" style={{ marginBottom: 10 }}><h2>{t('cp_title')}</h2></div>
      <div className="fields">
        <div className="sect"><Icon name="user" size={16} />{t('cp_s_identity')}</div>
        {text('numeroDossier', true, 60)}
        {text('alias')}
        {select('nationalite', NATIONALITES, true)}
        {text('lieuNaissance')}
        {select('typePiece', TYPES_PIECE, true)}
        {f.typePiece === 'CIN' && (
          <label><span>{t('cp_numeroPiece')}<Req /></span>
            <input type="text" required maxLength={20} dir="ltr" value={cin} onChange={(e) => onCin(e.target.value)} autoComplete="off" />{err('cin')}</label>
        )}
        {pieceWithNumber && f.typePiece !== 'CIN' && text('numeroPiece', true, 40)}
        {text('adresse', false, 300, 'full')}

        <div className="sect"><Icon name="alert" size={16} />{t('cp_s_care')}</div>
        {date('dateAccueil', true)}
        <fieldset className="full multi">
          <legend>{t('cp_situationDifficulte')}<Req /> <small>({t('cp_multi')})</small></legend>
          <div className="seg wrap">
            {DIFFICULTES.map((o) => (
              <label key={o.v}><input type="checkbox" checked={difficultes.includes(o.v)} onChange={() => toggleDifficulte(o.v)} />{capeLabel(lang, o)}</label>
            ))}
          </div>{err('situationDifficulte')}
        </fieldset>
        {difficultes.includes('AUTRE') && text('situationDifficulteAutre', true, 200)}
        {date('dateSortie')}
        {text('motifSortie', false, 500, 'span2')}
        {difficultes.includes('VIOLENCE') && (<>
          <div className="sect"><Icon name="alert" size={16} />{t('cp_s_violence')}</div>
          {text('typeViolence', true, 200)}
          {text('degreViolence', false, 120)}
          {text('sourceViolence', false, 200)}
          {text('lieuViolence', false, 200)}
          {date('dateViolence')}
          {select('violenceRepetee', OUI_NON)}
          {area('observationViolence', false, 4000)}
        </>)}
        <label><span>{t('cp_visitesADomicile')}<Req /></span>
          <div className="seg" role="radiogroup" aria-required="true">
            <label><input type="radio" name="cp_visites" required checked={f.visitesADomicile === true} onChange={() => set('visitesADomicile', true)} />{t('fi_yes')}</label>
            <label><input type="radio" name="cp_visites" checked={f.visitesADomicile === false} onChange={() => set('visitesADomicile', false)} />{t('fi_no')}</label>
          </div>{err('visitesADomicile')}</label>

        <div className="sect"><Icon name="users" size={16} />{t('cp_s_family')}</div>
        {select('situationFamiliale', FAMILIALES, true)}
        {f.situationFamiliale === 'AUTRE' && text('situationFamilialeAutre', true, 200, 'span2')}
        {text('nomPere')}
        {text('nomMere')}
        {text('nomTuteur')}
        {text('telephoneParent', false, 30)}
        {text('adresseParent', false, 300, 'span2')}
        {area('temoignageFamille', false, 2000)}

        <div className="sect"><Icon name="asso" size={16} />{t('cp_s_social')}</div>
        {select('situationScolaire', SCOLAIRES, true)}
        {select('situationProfessionnelle', PROFESSIONNELLES, true)}
        {text('sourceRevenu', false, 200)}
        {select('revenuMensuel', REVENUS)}
        {select('couvertureSociale', COUVERTURES)}

        <div className="sect"><Icon name="bolt" size={16} />{t('cp_s_health')}</div>
        <label><span>{t('cp_handicap')}<Req /></span>
          <div className="seg" role="radiogroup" aria-required="true">
            <label><input type="radio" name="cp_handicap" required checked={f.handicap === true} onChange={() => set('handicap', true)} />{t('fi_yes')}</label>
            <label><input type="radio" name="cp_handicap" checked={f.handicap === false} onChange={() => onChange({ ...f, handicap: false, typeHandicap: '' })} />{t('fi_no')}</label>
          </div>{err('handicap')}</label>
        {f.handicap === true && select('typeHandicap', HANDICAPS, true)}
        {area('descriptionPhysique', true)}
        {select('etatSantePsychique', PSYCHIQUES)}
        {select('etatComportement', COMPORTEMENTS)}

        <div className="sect"><Icon name="form" size={16} />{t('cp_s_notes')}</div>
        {area('description')}
      </div>
    </div>
  );
}
