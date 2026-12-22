'use client';
import { useEffect, useRef } from 'react';
import 'leaflet/dist/leaflet.css';
import { Geometry, inShape } from '@/lib/geo';
import { useI18n } from '@/lib/i18n';

const LAYERS = [
  { key: 'plan', label: 'map_plan', url: 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}', opts: { maxZoom: 18, attribution: 'Esri' } },
  { key: 'sat', label: 'map_sat', url: 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}', opts: { maxZoom: 18, attribution: 'Esri' } },
  { key: 'light', label: 'map_light', url: 'https://{s}.basemaps.cartocdn.com/rastertiles/voyager/{z}/{x}/{y}{r}.png', opts: { maxZoom: 19, subdomains: 'abcd', attribution: '© OpenStreetMap contributors © CARTO' } },
];
const KEY = 'mapLayer';
const savedLayer = () => { try { const v = window.localStorage.getItem(KEY); return LAYERS.some((l) => l.key === v) ? v : 'plan'; } catch { return 'plan'; } };
const MOROCCO: [number, number] = [31.8, -7.1];

/** Esri street map (Leaflet). Click to set the position; `readOnly` only shows the marker. */
export type Bounds = { minLat: number; maxLat: number; minLng: number; maxLng: number };
const TOL = 0.0005;
export const inBounds = (b: Bounds | null | undefined, la: number, ln: number) => !b || (la >= b.minLat - TOL && la <= b.maxLat + TOL && ln >= b.minLng - TOL && ln <= b.maxLng + TOL);

export function MapPicker({ lat, lng, onPick, readOnly, height = 300, bounds, shape, onReject }: { lat: string; lng: string; onPick?: (lat: number, lng: number) => void; readOnly?: boolean; height?: number; bounds?: Bounds | null; shape?: Geometry | null; onReject?: () => void }) {
  const { t } = useI18n();
  const tr = useRef(t);
  tr.current = t;
  const box = useRef<HTMLDivElement>(null);
  const state = useRef<{ map: any; marker: any; L: any; rect?: any } | null>(null);
  const boundsRef = useRef(bounds);
  boundsRef.current = bounds;
  const shapeRef = useRef(shape);
  shapeRef.current = shape;
  const reject = useRef(onReject);
  reject.current = onReject;
  const pick = useRef(onPick);
  pick.current = onPick;

  useEffect(() => {
    let dead = false;
    import('leaflet').then((mod) => {
      const L = (mod as any).default ?? mod;
      if (dead || !box.current || state.current) return;
      const map = L.map(box.current, { scrollWheelZoom: !readOnly }).setView(MOROCCO, 5);
      const base: Record<string, any> = {};
      LAYERS.forEach((l) => { base[tr.current(l.label)] = L.tileLayer(l.url, l.opts); });
      const cur = LAYERS.find((l) => l.key === savedLayer()) ?? LAYERS[0];
      base[tr.current(cur.label)].addTo(map);
      L.control.layers(base, {}, { collapsed: true, position: 'topright' }).addTo(map);
      map.on('baselayerchange', (ev: any) => {
        const l = LAYERS.find((x) => tr.current(x.label) === ev.name);
        if (l) { try { window.localStorage.setItem(KEY, l.key); } catch { /* ignore */ } }
      });
      state.current = { map, marker: null, L };
      if (!readOnly) map.on('click', (e: any) => {
        const la = Number(e.latlng.lat.toFixed(6)), ln = Number(e.latlng.lng.toFixed(6));
        if (!(shapeRef.current ? inShape(shapeRef.current, la, ln) : inBounds(boundsRef.current, la, ln))) { reject.current?.(); return; }
        pick.current?.(la, ln);
      });
      drawBounds(state.current, boundsRef.current, shapeRef.current);
      if (!boundsRef.current && !shapeRef.current) place(state.current, lat, lng, true); else place(state.current, lat, lng, false);
    });
    return () => { dead = true; state.current?.map.remove(); state.current = null; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => { if (state.current) place(state.current, lat, lng, false); }, [lat, lng]);
  useEffect(() => { if (state.current) drawBounds(state.current, bounds ?? null, shape ?? null); }, [bounds?.minLat, bounds?.maxLat, bounds?.minLng, bounds?.maxLng, shape]); // eslint-disable-line react-hooks/exhaustive-deps

  return <div ref={box} style={{ height, borderRadius: 12, overflow: 'hidden', border: '1.5px solid var(--line)' }} role="application" aria-label="map" />;
}

/** The allowed area (commune): a green rectangle the map zooms to. */
function drawBounds(s: { map: any; L: any; rect?: any }, b: Bounds | null | undefined, shape?: Geometry | null) {
  s.rect?.remove(); s.rect = null;
  if (shape) {
    s.rect = s.L.geoJSON({ type: 'Feature', properties: {}, geometry: shape }, { style: { color: '#2f8f0f', weight: 2, fillOpacity: 0.06 }, interactive: false }).addTo(s.map);
    s.map.fitBounds(s.rect.getBounds(), { padding: [20, 20] });
    return;
  }
  if (!b) return;
  const bb: [[number, number], [number, number]] = [[b.minLat, b.minLng], [b.maxLat, b.maxLng]];
  s.rect = s.L.rectangle(bb, { color: '#2f8f0f', weight: 2, fillOpacity: 0.06, interactive: false }).addTo(s.map);
  s.map.fitBounds(bb, { padding: [20, 20] });
}

function place(s: { map: any; marker: any; L: any }, lat: string, lng: string, first: boolean) {
  const la = parseFloat(lat), ln = parseFloat(lng);
  if (Number.isNaN(la) || Number.isNaN(ln)) { s.marker?.remove(); s.marker = null; return; }
  if (!s.marker) s.marker = s.L.circleMarker([la, ln], { radius: 9, color: '#fff', weight: 3, fillColor: '#2f8f0f', fillOpacity: 1 }).addTo(s.map);
  else s.marker.setLatLng([la, ln]);
  if (first) s.map.setView([la, ln], 13); else s.map.panTo([la, ln]);
}
