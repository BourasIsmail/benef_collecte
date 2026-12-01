package ma.entraide.suivi.service;

import ma.entraide.suivi.security.AppUserPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Global switches stored in app_settings. */
@Service
public class SettingsService {
    static final String PROVINCE_ENTRY = "province_entry_open";

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public SettingsService(JdbcTemplate jdbc, AuditService audit) { this.jdbc = jdbc; this.audit = audit; }

    /** True when province accounts may create/update/delete beneficiaries (default: open). */
    @Transactional(readOnly = true)
    public boolean provinceEntryOpen() {
        var v = jdbc.queryForList("select value from app_settings where name = ?", String.class, PROVINCE_ENTRY);
        return v.isEmpty() || !"false".equalsIgnoreCase(v.get(0));
    }

    @Transactional
    public void setProvinceEntryOpen(AppUserPrincipal admin, boolean open) {
        jdbc.update("insert into app_settings (name, value) values (?, ?) on duplicate key update value = values(value)",
                PROVINCE_ENTRY, String.valueOf(open));
        audit.log(admin.email(), open ? "ENTRY_UNFROZEN" : "ENTRY_FROZEN", "Setting", null,
                open ? "Saisie rouverte pour les provinces" : "Saisie gelée pour les provinces (lecture seule)");
    }
}
