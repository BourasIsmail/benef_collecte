'use client';
import { useEffect, useRef, useState } from 'react';
import 'maplibre-gl/dist/maplibre-gl.css';
import { Geometry, inShape } from '@/lib/geo';
import { useI18n } from '@/lib/i18n';

/** Vector basemaps (OpenFreeMap, data © OpenStreetMap contributors) and Esri satellite imagery. */
const STYLES: Record<string, string | object> = {
  plan: 'https://tiles.openfreemap.org/styles/liberty',
  light: 'https://tiles.openfreemap.org/styles/positron',
  sat: {
    version: 8,
    sources: { esri: { type: 'raster', tiles: ['https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}'], tileSize: 256, maxzoom: 18, attribution: 'Esri' } },
    layers: [{ id: 'esri', type: 'raster', source: 'esri' }],
  },
};
const LAYERS = [{ key: 'plan', label: 'map_plan' }, { key: 'sat', label: 'map_sat' }, { key: 'light', label: 'map_light' }];
const KEY = 'mapLayer';
const savedLayer = () => { try { const v = window.localStorage.getItem(KEY); return LAYERS.some((l) => l.key === v) ? (v as string) : 'plan'; } catch { return 'plan'; } };
const MOROCCO: [number, number] = [-7.1, 31.8]; // lng, lat

export type Bounds = { minLat: number; maxLat: number; minLng: number; maxLng: number };
const TOL = 0.0005;
export const inBounds = (b: Bounds | null | undefined, la: number, ln: number) => !b || (la >= b.minLat - TOL && la <= b.maxLat + TOL && ln >= b.minLng - TOL && ln <= b.maxLng + TOL);

/** Map (MapLibre). Click to set the position; `readOnly` only shows the marker. `shape`/`bounds` is the commune: drawn in green, clicks outside are refused. */
export function MapPicker({ lat, lng, onPick, readOnly, height = 300, bounds, shape, onReject }: { lat: string; lng: string; onPick?: (lat: number, lng: number) => void; readOnly?: boolean; height?: number; bounds?: Bounds | null; shape?: Geometry | null; onReject?: () => void }) {
  const { t, lang } = useI18n();
  const tr = useRef(t); tr.current = t;
  const langRef = useRef(lang); langRef.current = lang;
  const box = useRef<HTMLDivElement>(null);
  const st = useRef<{ map: any; lib: any; marker: any } | null>(null);
  const pick = useRef(onPick); pick.current = onPick;
  const reject = useRef(onReject); reject.current = onReject;
  const boundsRef = useRef(bounds); boundsRef.current = bounds;
  const shapeRef = useRef(shape); shapeRef.current = shape;
  const pos = useRef({ lat, lng }); pos.current = { lat, lng };
  const [layer, setLayer] = useState('plan');

  useEffect(() => {
    let dead = false;
    const initial = savedLayer();
    setLayer(initial);
    import('maplibre-gl').then((mod) => {
      const lib: any = (mod as any).default ?? mod;
      if (dead || !box.current || st.current) return;
      // Arabic needs the right-to-left text plugin (joins letters, reverses direction); served from /public, loaded only when a label needs it
      try { if (lib.getRTLTextPluginStatus?.() === 'unavailable') lib.setRTLTextPlugin('/mapbox-gl-rtl-text.js', true); } catch { /* already set */ }
      const map = new lib.Map({ container: box.current, style: STYLES[initial], center: MOROCCO, zoom: 4.6, attributionControl: { compact: true } });
      map.addControl(new lib.NavigationControl({ showCompass: false }), 'top-left');
      st.current = { map, lib, marker: null };
      map.on('style.load', () => { overlay(); labels(); });
      map.on('load', () => { fit(true); });
      if (!readOnly) map.on('click', (e: any) => {
        const la = Number(e.lngLat.lat.toFixed(6)), ln = Number(e.lngLat.lng.toFixed(6));
        const ok = shapeRef.current ? inShape(shapeRef.current, la, ln) : inBounds(boundsRef.current, la, ln);
        if (!ok) { reject.current?.(); return; }
        pick.current?.(la, ln);
      });
      marker();
    });
    return () => { dead = true; st.current?.map.remove(); st.current = null; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  /** Commune outline (or its rectangle) as a green area. */
  function overlay() {
    const s = st.current; if (!s) return;
    const map = s.map;
    const g = shapeRef.current ?? (boundsRef.current ? rect(boundsRef.current) : null);
    const data = { type: 'FeatureCollection', features: g ? [{ type: 'Feature', properties: {}, geometry: g }] : [] };
    const src = map.getSource('commune');
    if (src) { src.setData(data); return; }
    if (!map.isStyleLoaded() && !map.getStyle()) return;
    map.addSource('commune', { type: 'geojson', data });
    map.addLayer({ id: 'commune-fill', type: 'fill', source: 'commune', paint: { 'fill-color': '#2f8f0f', 'fill-opacity': 0.1 } });
    map.addLayer({ id: 'commune-line', type: 'line', source: 'commune', paint: { 'line-color': '#2f8f0f', 'line-width': 2.5 } });
  }

  /** Names in the language of the interface when the basemap has them. */
  function labels() {
    const s = st.current; if (!s) return;
    const style = s.map.getStyle(); if (!style?.layers) return;
    const l = langRef.current === 'ar' ? 'ar' : 'fr';
    for (const ly of style.layers) {
      if (ly.type === 'symbol' && ly.layout && ly.layout['text-field'] !== undefined) {
        try { s.map.setLayoutProperty(ly.id, 'text-field', ['coalesce', ['get', 'name:' + l], ['get', 'name:latin'], ['get', 'name']]); } catch { /* ignore */ }
      }
    }
  }

  function fit(first: boolean) {
    const s = st.current; if (!s) return;
    const b = boundsRef.current;
    if (shapeRef.current) { const bb = geomBounds(shapeRef.current); s.map.fitBounds(bb, { padding: 30, duration: first ? 0 : 500 }); }
    else if (b) s.map.fitBounds([[b.minLng, b.minLat], [b.maxLng, b.maxLat]], { padding: 30, duration: first ? 0 : 500 });
    else {
      const la = parseFloat(pos.current.lat), ln = parseFloat(pos.current.lng);
      if (!Number.isNaN(la) && !Number.isNaN(ln)) s.map.jumpTo({ center: [ln, la], zoom: 13 });
    }
  }

  function marker() {
    const s = st.current; if (!s) return;
    const la = parseFloat(pos.current.lat), ln = parseFloat(pos.current.lng);
    if (Number.isNaN(la) || Number.isNaN(ln)) { s.marker?.remove(); s.marker = null; return; }
    if (!s.marker) {
      const el = document.createElement('div');
      el.style.cssText = 'width:18px;height:18px;border-radius:50%;background:#2f8f0f;border:3px solid #fff;box-shadow:0 1px 4px rgba(0,0,0,.45)';
      s.marker = new s.lib.Marker({ element: el }).setLngLat([ln, la]).addTo(s.map);
    } else s.marker.setLngLat([ln, la]);
    if (!boundsRef.current && !shapeRef.current) s.map.easeTo({ center: [ln, la], duration: 300 });
  }

  useEffect(() => { marker(); }, [lat, lng]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => { if (st.current) { overlay(); fit(false); } }, [bounds?.minLat, bounds?.maxLat, bounds?.minLng, bounds?.maxLng, shape]); // eslint-disable-line react-hooks/exhaustive-deps
  useEffect(() => { if (st.current) labels(); }, [lang]); // eslint-disable-line react-hooks/exhaustive-deps

  function choose(key: string) {
    setLayer(key);
    try { window.localStorage.setItem(KEY, key); } catch { /* ignore */ }
    st.current?.map.setStyle(STYLES[key]);
  }

  return (
    <div style={{ position: 'relative', height, borderRadius: 12, overflow: 'hidden', border: '1.5px solid var(--line)' }}>
      <div ref={box} style={{ position: 'absolute', inset: 0 }} role="application" aria-label="map" />
      <div style={{ position: 'absolute', top: 8, insetInlineEnd: 8, display: 'flex', gap: 4, background: 'rgba(255,255,255,.92)', borderRadius: 8, padding: 3, boxShadow: '0 1px 4px rgba(0,0,0,.25)' }}>
        {LAYERS.map((l) => (
          <button key={l.key} type="button" onClick={() => choose(l.key)} aria-pressed={layer === l.key}
            style={{ border: 0, borderRadius: 6, padding: '4px 9px', fontSize: 12.5, cursor: 'pointer', background: layer === l.key ? '#2f8f0f' : 'transparent', color: layer === l.key ? '#fff' : 'var(--ink)' }}>{t(l.label)}</button>
        ))}
      </div>
    </div>
  );
}

function rect(b: Bounds) {
  return { type: 'Polygon', coordinates: [[[b.minLng, b.minLat], [b.maxLng, b.minLat], [b.maxLng, b.maxLat], [b.minLng, b.maxLat], [b.minLng, b.minLat]]] };
}

function geomBounds(g: Geometry): [[number, number], [number, number]] {
  let x0 = 180, y0 = 90, x1 = -180, y1 = -90;
  const polys = (g.type === 'Polygon' ? [g.coordinates] : g.coordinates) as number[][][][];
  for (const p of polys) for (const rg of p) for (const [x, y] of rg) { x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y); }
  return [[x0, y0], [x1, y1]];
}
