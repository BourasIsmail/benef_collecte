package ma.entraide.suivi.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import ma.entraide.suivi.domain.Beneficiary;
import ma.entraide.suivi.domain.BeneficiaryAssignment;
import ma.entraide.suivi.domain.Etablissement;
import ma.entraide.suivi.repo.AssignmentRepository;
import ma.entraide.suivi.repo.BeneficiaryRepository;
import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.web.ApiException;
import ma.entraide.suivi.web.Dtos.AssignmentDto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/** Assignment history: every stay of a beneficiary in an établissement, with the fiche as it was when the beneficiary left. */
@Service
public class HistoryService {
    private final AssignmentRepository assignments;
    private final BeneficiaryRepository beneficiaries;
    private final Scope scope;
    private final ObjectMapper mapper;

    public HistoryService(AssignmentRepository assignments, BeneficiaryRepository beneficiaries, Scope scope, ObjectMapper mapper) {
        this.assignments = assignments; this.beneficiaries = beneficiaries; this.scope = scope; this.mapper = mapper;
    }

    private static String code(Etablissement e) { return e.getCategory() == null ? null : e.getCategory().getCode(); }

    private BeneficiaryAssignment open(Long beneficiaryId, Etablissement e, LocalDate from, String by) {
        BeneficiaryAssignment a = new BeneficiaryAssignment();
        a.setBeneficiaryId(beneficiaryId);
        a.setEtablissement(e);
        a.setCategoryCode(code(e));
        a.setStartDate(from);
        a.setCreatedBy(by);
        return assignments.save(a);
    }

    /** First assignment of a newly created beneficiary. */
    @Transactional
    public void start(Beneficiary b, AppUserPrincipal me) {
        open(b.getId(), b.getEtablissement(), LocalDate.now(), me.email());
    }

    /** The beneficiary moves from `old` (whose fiche was `oldFiche`) to `now`: closes the current stay and opens the next one. */
    @Transactional
    public void transfer(Beneficiary b, Etablissement old, String oldFiche, Etablissement now, AppUserPrincipal me) {
        if (!old.getProvince().getId().equals(now.getProvince().getId()) && !Scope.isAdmin(me))
            throw new ApiException(HttpStatus.FORBIDDEN, "TRANSFER_ADMIN_ONLY");
        LocalDate today = LocalDate.now();
        BeneficiaryAssignment cur = assignments.findFirstByBeneficiaryIdAndEndDateIsNullOrderByIdDesc(b.getId())
                .orElseGet(() -> open(b.getId(), old, today, me.email()));
        cur.setEndDate(today);
        cur.setFiche(withExitDate(oldFiche, code(old)));
        assignments.save(cur);
        open(b.getId(), now, today, me.email());
    }

    /** Leaving a CAPE centre fills the exit date automatically (when it was not entered). */
    private String withExitDate(String fiche, String category) {
        if (fiche == null || fiche.isBlank() || !"cape".equals(category)) return fiche;
        try {
            ObjectNode n = (ObjectNode) mapper.readTree(fiche);
            if (!n.hasNonNull("dateSortie")) n.put("dateSortie", LocalDate.now().toString());
            return mapper.writeValueAsString(n);
        } catch (Exception ex) { return fiche; }
    }

    /** True when the beneficiary is, or ever was, in a CAPE centre (the suivi stays readable). */
    @Transactional(readOnly = true)
    public boolean hadCape(Long beneficiaryId) { return assignments.existsByBeneficiaryIdAndCategoryCode(beneficiaryId, "cape"); }

    @Transactional(readOnly = true)
    public List<AssignmentDto> history(AppUserPrincipal me, Long beneficiaryId) {
        Beneficiary b = beneficiaries.findById(beneficiaryId).filter(x -> "ACTIF".equals(x.getStatut()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
        var v = scope.of(me);
        if (!v.sees(b.getEtablissement())) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
        return assignments.findByBeneficiaryIdOrderByStartDateDescIdDesc(beneficiaryId).stream()
                .filter(a -> v.domainOk(a.getCategoryCode())).map(a -> {
            Etablissement e = a.getEtablissement();
            Object fiche = null;
            if (a.getFiche() != null) { try { fiche = mapper.readValue(a.getFiche(), java.util.Map.class); } catch (Exception ignore) { /* unreadable snapshot: omitted */ } }
            return new AssignmentDto(a.getId(), e.getId(), e.getNomAr(), e.getAssociation().getNomAr(), e.getProvince().getNomFr(), e.getProvince().getNomAr(),
                    e.getCategory() == null ? null : e.getCategory().getNomFr(), e.getCategory() == null ? null : e.getCategory().getNomAr(),
                    a.getCategoryCode(), a.getStartDate(), a.getEndDate(), fiche, a.getCreatedBy());
        }).toList();
    }
}
