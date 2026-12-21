package ma.entraide.suivi.suivirh;

import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.service.AuditService;
import ma.entraide.suivi.service.PersonnelService;
import ma.entraide.suivi.suivirh.SuiviRhDtos.*;
import ma.entraide.suivi.web.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class SuiviRhService {
    private static final int MAX_IMPORT = 500;

    private final SuiviRhClient client;
    private final PersonnelService personnel;
    private final AuditService audit;

    public SuiviRhService(SuiviRhClient client, PersonnelService personnel, AuditService audit) {
        this.client = client; this.personnel = personnel; this.audit = audit;
    }

    public boolean configured() { return client.configured(); }

    public List<Province> provinces() { return client.provinces(); }

    public List<Person> persons(long provinceId) {
        Set<String> done = personnel.importedPprs();
        return client.persons(provinceId).stream().map(p -> p.withImported(done.contains(p.ppr()))).toList();
    }

    /** Identity and grade are re-read from SUIVI RH here: names or grades sent by the browser are ignored. */
    @Transactional
    public ImportResult importPersons(AppUserPrincipal me, ImportRequest r) {
        if (r.suiviRhProvinceId() == null || r.persons() == null || r.persons().isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "PERSONNEL_INVALID", Map.of("field", "persons"));
        if (r.persons().size() > MAX_IMPORT) throw new ApiException(HttpStatus.BAD_REQUEST, "PERSONNEL_INVALID", Map.of("field", "persons"));
        String type = PersonnelService.requireType(r.typePersonnel());
        var etab = personnel.writableEtab(me, r.etablissementId());
        Long[] pp = personnel.programme(me, etab, r.programmeId(), r.prestationId(), null, null);
        Map<String, Person> byPpr = new HashMap<>();
        for (Person p : client.persons(r.suiviRhProvinceId())) byPpr.put(p.ppr(), p);
        Set<String> done = personnel.importedPprs();
        int created = 0;
        List<Skipped> skipped = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (PersonRef ref : r.persons()) {
            String ppr = ref == null ? null : ref.ppr();
            if (ppr == null || !seen.add(ppr)) continue;
            Person p = byPpr.get(ppr);
            if (p == null) { skipped.add(new Skipped(ppr, "UNKNOWN")); continue; }
            if (done.contains(ppr)) { skipped.add(new Skipped(ppr, "ALREADY_IMPORTED")); continue; }
            personnel.insertImported(me, etab, type, ppr, p.matricule(), p.nameFr(), p.nameAr(),
                    p.gradeAr(), p.gradeFr(), p.echelle(), pp[0], pp[1], r.dateAffectation());
            created++;
        }
        audit.log(me.email(), "PERSONNEL_IMPORT_SUIVIRH", "Etablissement", etab.getId(), created + " créés, " + skipped.size() + " ignorés");
        return new ImportResult(created, skipped);
    }

    /**
     * Person in charge chosen from SUIVI RH when saving an établissement: identity is re-read server-side, the agent is imported
     * (affected to this établissement) unless already there, and its personnel id is returned. Runs in the caller's transaction.
     */
    public Long importResponsable(AppUserPrincipal me, ma.entraide.suivi.domain.Etablissement etab, Long suiviRhProvinceId, String ppr) {
        if (suiviRhProvinceId == null || ppr == null || ppr.isBlank()) throw new ApiException(HttpStatus.BAD_REQUEST, "PERSONNEL_INVALID", Map.of("field", "responsablePpr"));
        Long[] existing = personnel.findByPpr(ppr);
        if (existing != null) {
            if (!existing[1].equals(etab.getId())) throw new ApiException(HttpStatus.CONFLICT, "RESPONSABLE_ELSEWHERE");
            return existing[0];
        }
        Person p = client.persons(suiviRhProvinceId).stream().filter(x -> ppr.equals(x.ppr())).findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "PERSONNEL_INVALID", Map.of("field", "responsablePpr")));
        Long id = personnel.insertImported(me, etab, "DIRECTEUR", ppr, p.matricule(), p.nameFr(), p.nameAr(), p.gradeAr(), p.gradeFr(), p.echelle(), null, null, null);
        audit.log(me.email(), "PERSONNEL_IMPORT_SUIVIRH", "Etablissement", etab.getId(), "responsable " + ppr);
        return id;
    }
}
