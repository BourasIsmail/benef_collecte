package ma.entraide.suivi.suivirh;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import ma.entraide.suivi.web.ApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SuiviRhClientTest {
    private HttpServer server;
    private final AtomicInteger calls = new AtomicInteger();
    private final Map<String, String> lastHeaders = new ConcurrentHashMap<>();
    private volatile int status = 200;
    private volatile String cfHeader = null;
    private volatile String body = "[{\"id\":1,\"name_trans\":{\"ar\":\"طنجة\",\"fr\":\"Tanger-Assilah\"}}]";

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            calls.incrementAndGet();
            lastHeaders.clear();
            ex.getRequestHeaders().forEach((k, v) -> lastHeaders.put(k.toLowerCase(), v.get(0)));
            lastHeaders.put("path", ex.getRequestURI().getPath());
            if (cfHeader != null) ex.getResponseHeaders().add("cf-mitigated", cfHeader);
            byte[] b = body.getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(status, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() { server.stop(0); }

    private SuiviRhClient client(String auth, String token, String secret) {
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        return new SuiviRhClient(new SuiviRhProperties(url, auth, token, secret, Duration.ofMinutes(5), Duration.ofSeconds(5)), new ObjectMapper());
    }

    private static String code(Runnable r) { return assertThrows(ApiException.class, r::run).code(); }

    @Test void tokenHeader() {
        var p = client("token", "tok-123", null).provinces();
        assertEquals("tok-123", lastHeaders.get("x-internal-secret"));
        assertNull(lastHeaders.get("x-internal-signature"));
        assertEquals("/api/internal/v1/provinces", lastHeaders.get("path"));
        assertEquals("Tanger-Assilah", p.get(0).nameFr());
    }

    @Test void hmacHeaders() {
        client("hmac", null, "secret-key").provinces();
        String ts = lastHeaders.get("x-internal-timestamp");
        assertNotNull(ts);
        assertEquals(SuiviRhClient.sign("secret-key", "GET|/api/internal/v1/provinces|" + ts + "|"), lastHeaders.get("x-internal-signature"));
        assertNull(lastHeaders.get("x-internal-secret"));
    }

    @Test void knownSignature() {
        assertEquals("3d723f89d56422885d09ef03d2a423f092f0418df46d3d4b090c61e892b5e4ba", SuiviRhClient.sign("secret-key", "GET|/api/internal/v1/provinces|1700000000|"));
    }

    @Test void cacheHit() {
        var c = client("token", "t", null);
        c.provinces(); c.provinces();
        assertEquals(1, calls.get());
    }

    @Test void forbidden() { status = 403; assertEquals("SUIVIRH_HTTP_403", code(() -> client("token", "t", null).provinces())); }

    @Test void cloudflareChallenge() {
        status = 403; cfHeader = "challenge";
        assertEquals("SUIVIRH_CLOUDFLARE_CHALLENGE", code(() -> client("token", "t", null).provinces()));
    }

    @Test void badResponse() { body = "{\"not\":\"an array\"}"; assertEquals("SUIVIRH_BAD_RESPONSE", code(() -> client("token", "t", null).provinces())); }

    @Test void notConfigured() {
        var c = new SuiviRhClient(new SuiviRhProperties("", "hmac", null, null, null, null), new ObjectMapper());
        assertFalse(c.configured());
        assertEquals("SUIVIRH_NOT_CONFIGURED", code(c::provinces));
    }

    @Test void unreachable() {
        server.stop(0);
        assertEquals("SUIVIRH_UNREACHABLE", code(() -> client("token", "t", null).provinces()));
    }

    @Test void personsMapping() {
        body = "[{\"id\":42,\"matricule\":\"M1\",\"nom_prenom_ar\":\"أحمد\",\"nom_prenom_fr\":\"AHMED A\",\"grade\":{\"name_trans\":{\"ar\":\"متصرف\",\"fr\":\"Administrateur\"},\"echelle\":\"11\"}}]";
        var p = client("token", "t", null).persons(7).get(0);
        assertEquals("/api/internal/v1/personnes/province/7", lastHeaders.get("path"));
        assertEquals("42", p.ppr()); assertEquals("M1", p.matricule()); assertEquals("Administrateur", p.gradeFr()); assertEquals("11", p.echelle());
    }
}
