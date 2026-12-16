package ma.entraide.suivi.service;

import jakarta.persistence.EntityManager;
import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.web.Dtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Data-quality report: active beneficiaries whose mandatory fiche fields are missing (within the caller's perimeter). */
@Service
public class AnomalyService {
    private final EntityManager em;
    private final Scope scope;
    private final FicheCodec fiches;

    public AnomalyService(EntityManager em, Scope scope, FicheCodec fiches) { this.em = em; this.scope = scope; this.fiches = fiches; }

    @SuppressWarnings("unchecked")
    @Transactional(readOnly = true)
    public AnomalyReport report(AppUserPrincipal me, int limit) {
        var v = scope.of(me);
        var q = em.createNativeQuery("select b.id, b.nom_fr, b.prenom_fr, b.nom_ar, b.prenom_ar, e.nom_ar, a.nom_ar, p.nom_fr, p.nom_ar, cast(b.fiche as char), case when e.cape = 1 then 'cape' else c.code end "
                + "from beneficiaires b join etablissements e on e.id = b.etablissement_id join categories c on c.id = e.category_id "
                + "join associations a on a.id = e.association_id join provinces p on p.id = a.province_id "
                + "where b.statut = 'ACTIF' and (c.code in (:cats) or e.cape = 1) and (:all = true or p.id in (:ids)) and (:dom = 'ALL' or (:dom = 'CAPE' and e.cape = 1) or (:dom = 'EPS' and e.cape = 0)) "
                + "order by p.nom_fr, a.nom_ar, e.nom_ar, b.nom_fr, b.prenom_fr");
        var cats = new java.util.HashSet<>(Fiche.CATEGORIES); cats.add(FicheCape.CODE);
        q.setParameter("cats", cats);
        q.setParameter("all", v.all());
        q.setParameter("ids", v.ids());
        q.setParameter("dom", v.dom());
        List<Object[]> rows = q.getResultList();
        Map<String, Long> byField = new LinkedHashMap<>();
        List<AnomalyDto> items = new ArrayList<>();
        long total = 0;
        for (Object[] r : rows) {
            List<String> missing = fiches.missing((String) r[9], (String) r[10]);
            if (missing.isEmpty()) continue;
            total++;
            missing.forEach(f -> byField.merge(f, 1L, Long::sum));
            if (items.size() < limit)
                items.add(new AnomalyDto(((Number) r[0]).longValue(), (String) r[1], (String) r[2], (String) r[3], (String) r[4],
                        (String) r[5], (String) r[6], (String) r[7], (String) r[8], missing));
        }
        List<AnomalyField> fields = byField.entrySet().stream()
                .sorted((x, y) -> Long.compare(y.getValue(), x.getValue()))
                .map(e -> new AnomalyField(e.getKey(), e.getValue())).toList();
        return new AnomalyReport(total, rows.size(), fields, items);
    }
}
