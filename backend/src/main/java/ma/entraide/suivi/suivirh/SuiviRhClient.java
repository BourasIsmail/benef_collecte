package ma.entraide.suivi.suivirh;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.entraide.suivi.suivirh.SuiviRhDtos.Person;
import ma.entraide.suivi.suivirh.SuiviRhDtos.Province;
import ma.entraide.suivi.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * GET-only client of the SUIVI RH internal API. Results are cached per path (default 5 min) which keeps us far below
 * the 120 requests/minute limit. The browser never calls this API: everything goes through our backend.
 */
@Component
public class SuiviRhClient {
    static final String BASE_PATH = "/api/internal/v1";

    private record Cached(Instant expires, JsonNode body) {}

    private final SuiviRhProperties props;
    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(5)).build();
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public SuiviRhClient(SuiviRhProperties props, ObjectMapper mapper) { this.props = props; this.mapper = mapper; }

    public boolean configured() { return props.configured(); }

    public List<Province> provinces() {
        List<Province> out = new ArrayList<>();
        for (JsonNode n : array(get(BASE_PATH + "/provinces"))) {
            if (!n.hasNonNull("id")) continue;
            out.add(new Province(n.get("id").asLong(), text(n.path("name_trans").path("ar")), text(n.path("name_trans").path("fr"))));
        }
        return out;
    }

    public List<Person> persons(long provinceId) {
        List<Person> out = new ArrayList<>();
        for (JsonNode n : array(get(BASE_PATH + "/personnes/province/" + provinceId))) {
            String ppr = text(n.path("id"));
            if (ppr == null) continue;
            JsonNode g = n.path("grade");
            out.add(new Person(ppr, text(n.path("matricule")), text(n.path("nom_prenom_ar")), text(n.path("nom_prenom_fr")),
                    text(g.path("name_trans").path("ar")), text(g.path("name_trans").path("fr")), text(g.path("echelle")), false));
        }
        return out;
    }

    /** "GET|<path>|<timestamp>|" signed with HMAC-SHA256, lowercase hex. */
    public static String sign(String secret, String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            StringBuilder sb = new StringBuilder();
            for (byte b : mac.doFinal(payload.getBytes(StandardCharsets.UTF_8))) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    private JsonNode get(String path) {
        if (!props.configured()) throw unavailable("SUIVIRH_NOT_CONFIGURED");
        Cached c = cache.get(path);
        if (c != null && c.expires().isAfter(Instant.now())) return c.body();
        String base = props.baseUrl().trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(base + path)).GET().timeout(props.timeout()).header("Accept", "application/json");
        if (props.hmac()) {
            String ts = String.valueOf(Instant.now().getEpochSecond());
            rb.header("X-Internal-Timestamp", ts).header("X-Internal-Signature", sign(props.secret(), "GET|" + path + "|" + ts + "|"));
        } else {
            rb.header("X-Internal-Secret", props.token());
        }
        HttpResponse<String> res;
        try {
            res = http.send(rb.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable("SUIVIRH_UNREACHABLE");
        } catch (IOException | RuntimeException e) {
            throw unavailable("SUIVIRH_UNREACHABLE");
        }
        if (res.statusCode() != 200) {
            if (res.headers().firstValue("cf-mitigated").isPresent()) throw unavailable("SUIVIRH_CLOUDFLARE_CHALLENGE");
            int s = res.statusCode();
            throw unavailable(s == 401 || s == 403 || s == 404 || s == 429 || s == 500 ? "SUIVIRH_HTTP_" + s : "SUIVIRH_HTTP");
        }
        JsonNode body;
        try { body = mapper.readTree(res.body()); } catch (IOException e) { throw unavailable("SUIVIRH_BAD_RESPONSE"); }
        if (body == null || !body.isArray()) throw unavailable("SUIVIRH_BAD_RESPONSE");
        cache.put(path, new Cached(Instant.now().plus(props.cacheTtl()), body));
        return body;
    }

    private static Iterable<JsonNode> array(JsonNode n) { return n; }

    private static String text(JsonNode n) {
        if (n == null || n.isMissingNode() || n.isNull()) return null;
        String s = n.asText().trim();
        return s.isEmpty() ? null : s;
    }

    private static ApiException unavailable(String code) { return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, code); }
}
