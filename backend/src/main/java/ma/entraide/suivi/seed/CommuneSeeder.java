package ma.entraide.suivi.seed;

import com.fasterxml.jackson.core.type.TypeReference;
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

/** Loads the communes of the 82 provinces (seed/communes.json) when the table is empty. */
@Component @Order(2)
public class CommuneSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(CommuneSeeder.class);
    record CommuneSeed(String province, String nomAr) {}

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public CommuneSeeder(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc = jdbc; this.mapper = mapper; }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (jdbc.queryForObject("select count(*) from communes", Integer.class) > 0) return;
        Map<String, Long> provinces = new HashMap<>();
        jdbc.query("select id, code from provinces", rs -> { provinces.put(rs.getString(2), rs.getLong(1)); });
        List<CommuneSeed> list;
        try (InputStream in = new ClassPathResource("seed/communes.json").getInputStream()) { list = mapper.readValue(in, new TypeReference<>() {}); }
        List<Object[]> rows = list.stream().filter(c -> provinces.containsKey(c.province())).map(c -> new Object[]{provinces.get(c.province()), c.nomAr()}).toList();
        jdbc.batchUpdate("insert into communes (province_id, nom_ar) values (?, ?)", rows);
        log.info("Communes chargées : {}", rows.size());
    }
}
