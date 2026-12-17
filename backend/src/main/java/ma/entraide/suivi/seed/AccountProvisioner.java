package ma.entraide.suivi.seed;

import ma.entraide.suivi.config.AppProperties;
import ma.entraide.suivi.domain.AppUser;
import ma.entraide.suivi.domain.Role;
import ma.entraide.suivi.repo.ProvinceRepository;
import ma.entraide.suivi.repo.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

/**
 * One-off provisioning of the CAPE provincial accounts from a CSV file kept OUTSIDE the repository
 * (e-mail addresses are personal data): lines "email;province-code".
 * <ul>
 *   <li>APP_PROVISION_CAPE_FILE: path of the CSV inside the container. Nothing happens when unset.</li>
 *   <li>Accounts are created with role PROVINCE_CAPE, the default password and a mandatory change at first login; existing e-mails are left untouched.</li>
 *   <li>APP_PROVISION_PURGE=true: before creating them, deletes EVERY account whose role is not ADMIN, ADMIN_EPS or ADMIN_CAPE
 *       (only if the file holds at least one valid line). Irreversible: take a backup first.</li>
 * </ul>
 * Unset both variables after the run.
 */
@Component @Order(4)
public class AccountProvisioner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AccountProvisioner.class);
    private static final Pattern EMAIL = Pattern.compile("^[a-z0-9._%+\\-]+@[a-z0-9\\-]+(\\.[a-z0-9\\-]+)+$");

    private final UserRepository users;
    private final ProvinceRepository provinces;
    private final PasswordEncoder encoder;
    private final AppProperties props;
    private final TransactionTemplate tx;
    private final JdbcTemplate jdbc;
    private final String file;
    private final boolean purge;

    public AccountProvisioner(UserRepository users, ProvinceRepository provinces, PasswordEncoder encoder, AppProperties props, TransactionTemplate tx,
                              JdbcTemplate jdbc, @Value("${APP_PROVISION_CAPE_FILE:}") String file, @Value("${APP_PROVISION_PURGE:false}") boolean purge) {
        this.users = users; this.provinces = provinces; this.encoder = encoder; this.props = props; this.tx = tx; this.jdbc = jdbc;
        this.file = file; this.purge = purge;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        if (file == null || file.isBlank()) return;
        Path path = Path.of(file);
        if (!Files.isReadable(path)) throw new IllegalStateException("APP_PROVISION_CAPE_FILE illisible : " + file);
        var byCode = new HashMap<String, ma.entraide.suivi.domain.Province>();
        provinces.findAll().forEach(p -> byCode.put(p.getCode(), p));
        var wanted = new LinkedHashMap<String, String>(); // email -> province code
        int bad = 0;
        for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
            String[] c = line.trim().split(";");
            if (c.length < 2 || c[0].equalsIgnoreCase("email")) continue;
            String email = c[0].trim().toLowerCase(), code = c[1].trim();
            if (!EMAIL.matcher(email).matches() || !byCode.containsKey(code) || wanted.containsKey(email)) { bad++; continue; }
            wanted.put(email, code);
        }
        if (bad > 0) log.warn("Provisionnement CAPE : {} ligne(s) ignorée(s) (e-mail invalide, province inconnue ou doublon).", bad);
        if (wanted.isEmpty()) throw new IllegalStateException("Provisionnement CAPE : aucun compte valide dans " + file + ", rien n'a été modifié.");
        String hash = encoder.encode(props.defaultPassword());
        int[] n = {0, 0};
        tx.executeWithoutResult(s -> {
            if (purge) n[0] = jdbc.update("delete from users where role not in ('ADMIN','ADMIN_EPS','ADMIN_CAPE')");
            wanted.forEach((email, code) -> {
                if (users.findByEmailIgnoreCase(email).isPresent()) return;
                AppUser u = new AppUser();
                u.setEmail(email);
                u.setPasswordHash(hash);
                u.setRole(Role.PROVINCE_CAPE);
                u.setProvince(byCode.get(code));
                u.setEnabled(true);
                u.setMustChangePassword(true);
                users.save(u);
                n[1]++;
            });
        });
        log.info("Provisionnement CAPE terminé : {} compte(s) supprimé(s), {} compte(s) PROVINCE_CAPE créé(s) sur {} demandé(s). Retirez APP_PROVISION_CAPE_FILE / APP_PROVISION_PURGE.", n[0], n[1], wanted.size());
    }
}
