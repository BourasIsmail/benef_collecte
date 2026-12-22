/** GeoJSON Polygon / MultiPolygon (lng, lat) tests used by the map: same rule as the server (30 m tolerance along the border). */
export type Geometry = { type: 'Polygon' | 'MultiPolygon'; coordinates: number[][][] | number[][][][] };
type Ring = number[][];

function insideRing(ring: Ring, lat: number, lng: number) {
  let inside = false;
  for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
    const [xi, yi] = ring[i], [xj, yj] = ring[j];
    if ((yi > lat) !== (yj > lat) && lng < ((xj - xi) * (lat - yi)) / (yj - yi) + xi) inside = !inside;
  }
  return inside;
}

function distance(ring: Ring, lat: number, lng: number) {
  const mLat = 111320, mLng = 111320 * Math.cos((lat * Math.PI) / 180);
  let best = Infinity;
  for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
    const ax = (ring[j][0] - lng) * mLng, ay = (ring[j][1] - lat) * mLat, bx = (ring[i][0] - lng) * mLng, by = (ring[i][1] - lat) * mLat;
    const dx = bx - ax, dy = by - ay, len2 = dx * dx + dy * dy;
    const t = len2 === 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / len2));
    best = Math.min(best, Math.hypot(ax + t * dx, ay + t * dy));
  }
  return best;
}

export function inShape(g: Geometry | null | undefined, lat: number, lng: number, tolerance = 30): boolean {
  if (!g) return true;
  const polys = (g.type === 'Polygon' ? [g.coordinates] : g.coordinates) as Ring[][];
  for (const poly of polys) {
    if (insideRing(poly[0], lat, lng) && !poly.slice(1).some((h) => insideRing(h, lat, lng))) return true;
    if (poly.some((r) => distance(r, lat, lng) <= tolerance)) return true;
  }
  return false;
}
