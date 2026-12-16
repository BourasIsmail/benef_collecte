'use client';
import { useEffect, useRef } from 'react';
import 'leaflet/dist/leaflet.css';

const TILES = 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}';
const MOROCCO: [number, number] = [31.8, -7.1];

/** Esri street map (Leaflet). Click to set the position; `readOnly` only shows the marker. */
export function MapPicker({ lat, lng, onPick, readOnly, height = 300 }: { lat: string; lng: string; onPick?: (lat: number, lng: number) => void; readOnly?: boolean; height?: number }) {
  const box = useRef<HTMLDivElement>(null);
  const state = useRef<{ map: any; marker: any; L: any } | null>(null);
  const pick = useRef(onPick);
  pick.current = onPick;

  useEffect(() => {
    let dead = false;
    import('leaflet').then((mod) => {
      const L = (mod as any).default ?? mod;
      if (dead || !box.current || state.current) return;
      const map = L.map(box.current, { scrollWheelZoom: !readOnly }).setView(MOROCCO, 5);
      L.tileLayer(TILES, { maxZoom: 18, attribution: 'Esri' }).addTo(map);
      state.current = { map, marker: null, L };
      if (!readOnly) map.on('click', (e: any) => pick.current?.(Number(e.latlng.lat.toFixed(6)), Number(e.latlng.lng.toFixed(6))));
      place(state.current, lat, lng, true);
    });
    return () => { dead = true; state.current?.map.remove(); state.current = null; };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => { if (state.current) place(state.current, lat, lng, false); }, [lat, lng]);

  return <div ref={box} style={{ height, borderRadius: 12, overflow: 'hidden', border: '1.5px solid var(--line)' }} role="application" aria-label="map" />;
}

function place(s: { map: any; marker: any; L: any }, lat: string, lng: string, first: boolean) {
  const la = parseFloat(lat), ln = parseFloat(lng);
  if (Number.isNaN(la) || Number.isNaN(ln)) { s.marker?.remove(); s.marker = null; return; }
  if (!s.marker) s.marker = s.L.circleMarker([la, ln], { radius: 9, color: '#fff', weight: 3, fillColor: '#2f8f0f', fillOpacity: 1 }).addTo(s.map);
  else s.marker.setLatLng([la, ln]);
  if (first) s.map.setView([la, ln], 13); else s.map.panTo([la, ln]);
}
