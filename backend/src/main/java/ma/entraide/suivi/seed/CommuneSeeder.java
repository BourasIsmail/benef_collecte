package ma.entraide.suivi.seed;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Communes of the 82 provinces (seed/communes.json): loaded when the table is empty; then, once, the HCP code, the bounding box and the
 * real outline (seed/communes-geo.json, OpenStreetMap contributors, ODbL) are set on every commune.
 */
@Component @Order(2)
public class CommuneSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(CommuneSeeder.class);
    record CommuneSeed(String province, String nomAr, String hcp, Double minLng, Double maxLng, Double minLat, Double maxLat) {}

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public CommuneSeeder(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc = jdbc; this.mapper = mapper; }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        boolean empty = jdbc.queryForObject("select count(*) from communes", Integer.class) == 0;
        boolean noShape = jdbc.queryForObject("select count(*) from communes where shape is not null", Integer.class) == 0;
        if (!empty && !noShape) return;
        Map<String, Long> provinces = new HashMap<>();
        jdbc.query("select id, code from provinces", rs -> { provinces.put(rs.getString(2), rs.getLong(1)); });
        List<CommuneSeed> list;
        try (InputStream in = new ClassPathResource("seed/communes.json").getInputStream()) { list = mapper.readValue(in, new TypeReference<>() {}); }
        if (empty) {
            List<Object[]> rows = list.stream().filter(c -> provinces.containsKey(c.province())).map(c -> new Object[]{provinces.get(c.province()), c.nomAr()}).toList();
            jdbc.batchUpdate("insert into communes (province_id, nom_ar) values (?, ?)", rows);
            log.info("Communes chargées : {}", rows.size());
        }
        Map<String, JsonNode> shapes = new HashMap<>();
        try (InputStream in = new ClassPathResource("seed/communes-geo.json").getInputStream()) {
            mapper.readTree(in).fields().forEachRemaining(e -> shapes.put(e.getKey(), e.getValue()));
        }
        List<Object[]> upd = list.stream().filter(c -> provinces.containsKey(c.province())).map(c -> new Object[]{
                c.hcp(), c.minLng(), c.maxLng(), c.minLat(), c.maxLat(), c.hcp() != null && shapes.containsKey(c.hcp()) ? "{\"type\":\"MultiPolygon\",\"coordinates\":" + shapes.get(c.hcp()) + "}" : null,
                provinces.get(c.province()), c.nomAr()}).toList();
        // rectangles and outlines are replaced as a whole (earlier rectangles of doubtful communes are dropped)
        jdbc.batchUpdate("update communes set hcp_code = ?, min_lng = ?, max_lng = ?, min_lat = ?, max_lat = ?, shape = ? where province_id = ? and nom_ar = ?", upd);
        log.info("Contours des communes chargés : {}", shapes.size());
    }
}
