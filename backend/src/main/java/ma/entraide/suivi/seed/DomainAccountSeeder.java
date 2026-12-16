package ma.entraide.suivi.seed;

import ma.entraide.suivi.config.AppProperties;
import ma.entraide.suivi.domain.AppUser;
import ma.entraide.suivi.domain.Role;
import ma.entraide.suivi.repo.ProvinceRepository;
import ma.entraide.suivi.repo.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Accounts of the EPS / CAPE perimeters, created on any start when missing (so an existing database gets them too):
 * admin.eps@ and admin.cape@ (national), and per province {code}.eps@ and {code}.cape@.
 * Default password, change mandatory at first login.
 */
@Component @Order(3)
public class DomainAccountSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DomainAccountSeeder.class);

    private final UserRepository users;
    private final ProvinceRepository provinces;
    private final PasswordEncoder encoder;
    private final AppProperties props;
    private final TransactionTemplate tx;

    public DomainAccountSeeder(UserRepository users, ProvinceRepository provinces, PasswordEncoder encoder, AppProperties props, TransactionTemplate tx) {
        this.users = users; this.provinces = provinces; this.encoder = encoder; this.props = props; this.tx = tx;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (provinces.count() == 0) return;
        String hash = encoder.encode(props.defaultPassword());
        int[] created = {0};
        tx.executeWithoutResult(s -> {
            String d = "@" + props.emailDomain();
            add("admin.eps" + d, Role.ADMIN_EPS, null, hash, created);
            add("admin.cape" + d, Role.ADMIN_CAPE, null, hash, created);
            for (var p : provinces.findAll()) {
                add(p.getCode() + ".eps" + d, Role.PROVINCE_EPS, p, hash, created);
                add(p.getCode() + ".cape" + d, Role.PROVINCE_CAPE, p, hash, created);
            }
        });
        if (created[0] > 0) log.info("{} comptes EPS/CAPE créés (mot de passe par défaut, changement obligatoire).", created[0]);
    }

    private void add(String email, Role role, ma.entraide.suivi.domain.Province p, String hash, int[] created) {
        if (users.findByEmailIgnoreCase(email).isPresent()) return;
        AppUser u = new AppUser();
        u.setEmail(email.toLowerCase());
        u.setPasswordHash(hash);
        u.setRole(role);
        u.setProvince(p);
        u.setEnabled(true);
        u.setMustChangePassword(true);
        users.save(u);
        created[0]++;
    }
}
