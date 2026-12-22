package ma.entraide.suivi.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Point-in-commune test on a GeoJSON Polygon / MultiPolygon, with a small tolerance (metres) along the border. */
public final class CommuneGeo {
    private static final ObjectMapper mapper = new ObjectMapper();

    private CommuneGeo() {}

    public static boolean contains(String geoJson, double lat, double lng, double toleranceMeters) {
        try {
            JsonNode g = mapper.readTree(geoJson);
            JsonNode polys = "Polygon".equals(g.path("type").asText()) ? mapper.createArrayNode().add(g.path("coordinates")) : g.path("coordinates");
            double mPerLat = 111_320.0, mPerLng = 111_320.0 * Math.cos(Math.toRadians(lat));
            for (JsonNode poly : polys) {
                if (inside(poly.get(0), lat, lng) && (poly.size() == 1 || !anyHole(poly, lat, lng))) return true;
                for (JsonNode ring : poly) if (distance(ring, lat, lng, mPerLat, mPerLng) <= toleranceMeters) return true;
            }
            return false;
        } catch (Exception e) { return true; } // unreadable outline: do not block
    }

    private static boolean anyHole(JsonNode poly, double lat, double lng) {
        for (int i = 1; i < poly.size(); i++) if (inside(poly.get(i), lat, lng)) return true;
        return false;
    }

    private static boolean inside(JsonNode ring, double lat, double lng) {
        boolean in = false;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            double xi = ring.get(i).get(0).asDouble(), yi = ring.get(i).get(1).asDouble(), xj = ring.get(j).get(0).asDouble(), yj = ring.get(j).get(1).asDouble();
            if ((yi > lat) != (yj > lat) && lng < (xj - xi) * (lat - yi) / (yj - yi) + xi) in = !in;
        }
        return in;
    }

    private static double distance(JsonNode ring, double lat, double lng, double mLat, double mLng) {
        double best = Double.MAX_VALUE;
        for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
            double ax = (ring.get(j).get(0).asDouble() - lng) * mLng, ay = (ring.get(j).get(1).asDouble() - lat) * mLat;
            double bx = (ring.get(i).get(0).asDouble() - lng) * mLng, by = (ring.get(i).get(1).asDouble() - lat) * mLat;
            double dx = bx - ax, dy = by - ay, len2 = dx * dx + dy * dy;
            double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / len2));
            best = Math.min(best, Math.hypot(ax + t * dx, ay + t * dy));
        }
        return best;
    }
}
