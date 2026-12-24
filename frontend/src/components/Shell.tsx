'use client';
import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { ReactNode, useEffect, useRef, useState } from 'react';
import { api } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { useI18n } from '@/lib/i18n';
import { Icon } from '@/lib/icons';
import { canWrite, manageCatalog, meScope } from '@/lib/util';

const ROLE_ICON: Record<string, [string, string]> = { ADMIN: ['shield', 'c-brand'], PROVINCE: ['pin', 'c-brand'], REGIONAL: ['eye', 'c-sky'], ADMIN_EPS: ['shield', 'c-brand'], ADMIN_CAPE: ['shield', 'c-brand'], PROVINCE_EPS: ['pin', 'c-brand'], PROVINCE_CAPE: ['pin', 'c-brand'], PROVINCE_CAPE_EPS: ['pin', 'c-brand'] };

export function LangButton() {
  const { lang, setLang } = useI18n();
  return <button className="btn sm" onClick={() => setLang(lang === 'fr' ? 'ar' : 'fr')} type="button"><Icon name="globe" size={16} />{lang === 'fr' ? 'العربية' : 'Français'}</button>;
}

function NavGroup({ g, path, active, t }: { g: { label: string; icon: string; items: { href: string; icon: string; label: string; exact?: boolean; badge?: number }[] }; path: string; active: (h: string, e?: boolean) => boolean; t: (k: string) => string }) {
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  const cur = g.items.some((i) => active(i.href, i.exact));
  useEffect(() => { setOpen(false); }, [path]);
  useEffect(() => {
    const close = (e: Event) => { if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false); };
    const esc = (e: KeyboardEvent) => { if (e.key === 'Escape') setOpen(false); };
    document.addEventListener('mousedown', close); document.addEventListener('keydown', esc);
    return () => { document.removeEventListener('mousedown', close); document.removeEventListener('keydown', esc); };
  }, []);
  return (
    <div className="dd" ref={ref}>
      <button type="button" aria-haspopup="true" aria-expanded={open} aria-current={cur ? 'page' : undefined} onClick={() => setOpen(!open)}>
        <Icon name={g.icon} />{t(g.label)}<span className="car" aria-hidden>▾</span>
      </button>
      {open && <div className="dd-menu" role="menu">
        {g.items.map((i) => <Link key={i.href} href={i.href} role="menuitem" aria-current={active(i.href, i.exact) ? 'page' : undefined}><Icon name={i.icon} />{t(i.label)}{!!i.badge && <span className="pill" style={{ marginInlineStart: 6 }}>{i.badge}</span>}</Link>)}
      </div>}
    </div>
  );
}

export function Shell({ children }: { children: ReactNode }) {
  const { me, logout } = useAuth();
  const { t, lang } = useI18n();
  const path = usePathname();
  const [pending, setPending] = useState(0);
  useEffect(() => {
    if (!me) return;
    const load = () => api<{ pending: number }>('/orientations/count').then((r) => setPending(r.pending)).catch(() => undefined);
    load();
    window.addEventListener('orientations-changed', load);
    const timer = window.setInterval(load, 120000);
    return () => { window.removeEventListener('orientations-changed', load); window.clearInterval(timer); };
  }, [me, path]);
  if (!me) return null;
  type Item = { href: string; icon: string; label: string; exact?: boolean; badge?: number };
  const admin = me.role === 'ADMIN';
  const groups: { label: string; icon: string; items: Item[] }[] = [
    { label: 'nav_dashboard', icon: 'dash', items: [{ href: '/dashboard', icon: 'dash', label: 'nav_dashboard' }] },
    { label: 'nav_beneficiaries', icon: 'list', items: [
      { href: '/beneficiaries', icon: 'list', label: 'nav_list', exact: true },
      ...(canWrite(me) ? [{ href: '/beneficiaries/new', icon: 'form', label: 'nav_new' }] : []),
      { href: '/orientations', icon: 'check', label: 'nav_orientations', badge: pending },
    ] },
    { label: 'nav_structures', icon: 'etab', items: [
      { href: '/associations', icon: 'asso', label: 'nav_associations' },
      { href: '/etablissements', icon: 'etab', label: 'nav_etablissements' },
      { href: '/personnel', icon: 'users', label: 'nav_personnel' },
      ...(manageCatalog(me) ? [{ href: '/programmes', icon: 'list', label: 'nav_programmes' }] : []),
    ] },
    ...(admin ? [{ label: 'nav_admin', icon: 'shield', items: [
      { href: '/users', icon: 'users', label: 'nav_users' },
      { href: '/audit', icon: 'audit', label: 'nav_audit' },
    ] }] : []),
  ];
  const active = (h: string, exact?: boolean) => (exact ? (path === h || (/^\/beneficiaries\/\d+/.test(path))) : path === h || path.startsWith(h + '/'));
  const [ri, rc] = ROLE_ICON[me.role];
  return (
    <div className="page">
      <header className="hdr">
        <img className="lg" src="/logo.png" alt="Royaume du Maroc – Entraide Nationale" />
        <div className="tools">
          <div className="user">
            <span className={`chip ${rc}`} style={{ width: 40, height: 40 }}><Icon name={ri} /></span>
            <div><b>{t('role_' + me.role)}</b><small>{meScope(me, lang, t)}{canWrite(me) ? '' : ' · ' + t('readonly')}</small></div>
          </div>
          <LangButton />
          <button className="btn sm" onClick={logout} type="button"><Icon name="out" size={16} />{t('logout')}</button>
        </div>
      </header>
      <nav className="tabs" aria-label="Navigation">
        {groups.map((g) => g.items.length === 1
          ? <Link key={g.label} href={g.items[0].href} aria-current={active(g.items[0].href, g.items[0].exact) ? 'page' : undefined}><Icon name={g.icon} />{t(g.label)}</Link>
          : <NavGroup key={g.label} g={g} path={path} active={active} t={t} />)}
      </nav>
      {children}
    </div>
  );
}
