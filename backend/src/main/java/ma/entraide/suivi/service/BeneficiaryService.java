package ma.entraide.suivi.service;

import ma.entraide.suivi.domain.Beneficiary;
import ma.entraide.suivi.domain.Etablissement;
import ma.entraide.suivi.domain.Role;
import ma.entraide.suivi.repo.EtablissementRepository;
import ma.entraide.suivi.repo.BeneficiaryRepository;
import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.util.Text;
import ma.entraide.suivi.web.ApiException;
import ma.entraide.suivi.web.Dtos.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class BeneficiaryService {
    private static final Pattern CIN = Pattern.compile("^[A-Z]{1,2}[0-9]{4,8}$");
    private static final LocalDate MIN_DOB = LocalDate.of(1900, 1, 1);
    private static final java.util.Set<String> HANDICAP_TYPES = java.util.Set.of("MOTEUR", "AUDITIF", "VISUEL", "INTELLECTUEL", "MULTIPLE", "AUTRE");

    private final BeneficiaryRepository repo;
    private final EtablissementRepository etablissements;
    private final DedupService dedup;
    private final Scope scope;
    private final AuditService audit;
    private final SettingsService settings;
    private final FicheCodec fiches;
    private final HistoryService history;

    public BeneficiaryService(BeneficiaryRepository repo, EtablissementRepository etablissements, DedupService dedup,
                              Scope scope, AuditService audit, SettingsService settings, FicheCodec fiches, HistoryService history) {
        this.repo = repo; this.etablissements = etablissements; this.dedup = dedup; this.scope = scope; this.audit = audit; this.settings = settings; this.fiches = fiches; this.history = history;
    }

    @Transactional(readOnly = true)
    public PageDto<BeneficiaryDto> search(AppUserPrincipal me, String q, Long etabId, Long catId, Long assoId, Long provId, String sexe, int page, int size) {
        var v = scope.of(me);
        var p = repo.search(v.all(), v.ids(), v.dom(), etabId, catId, assoId, provId, blankToNull(sexe), Text.searchTerm(q),
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
        return new PageDto<>(p.getContent().stream().map(this::toDto).toList(), p.getTotalElements(), p.getNumber(), p.getSize());
    }

    @Transactional(readOnly = true)
    public List<BeneficiaryDto> exportAll(AppUserPrincipal me, String q, Long etabId, Long catId, Long assoId, Long provId, String sexe) {
        var v = scope.of(me);
        return repo.searchAll(v.all(), v.ids(), v.dom(), etabId, catId, assoId, provId, blankToNull(sexe), Text.searchTerm(q)).stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public BeneficiaryDto get(AppUserPrincipal me, Long id) {
        Beneficiary b = find(id);
        requireVisible(me, b);
        return toDtoFull(b, Scope.seesSuivi(me));
    }

    @Transactional(readOnly = true)
    public DedupService.Result check(AppUserPrincipal me, CheckRequest r) {
        return dedup.check(r.nomFr(), r.prenomFr(), r.dateNaissance(), r.excludeId(), scope.of(me));
    }

    @Transactional
    public BeneficiaryDto create(AppUserPrincipal me, BeneficiaryRequest r) {
        Etablissement a = writableEtablissement(me, r.etablissementId());
        validate(r);
        String cin = normCin(r.cin());
        if (cin != null && repo.existsByCin(cin)) throw new ApiException(HttpStatus.CONFLICT, "CIN_EXISTS");
        var res = dedup.check(r.nomFr(), r.prenomFr(), r.dateNaissance(), null, scope.of(me));
        if (!res.exact().isEmpty() && !r.confirmDuplicate()) throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE", res);
        Beneficiary b = new Beneficiary();
        b.setCreatedBy(me.email());
        apply(b, a, r, cin, me);
        repo.save(b);
        history.start(b, me);
        audit.log(me.email(), res.exact().isEmpty() ? "BENEFICIARY_CREATED" : "BENEFICIARY_CREATED_DUPLICATE_CONFIRMED", "Beneficiary", b.getId(), b.getDedupKey());
        return toDto(b);
    }

    @Transactional
    public BeneficiaryDto update(AppUserPrincipal me, Long id, BeneficiaryRequest r) {
        Beneficiary b = find(id);
        requireWritable(me, b);
        Etablissement a = writableEtablissement(me, r.etablissementId());
        validate(r);
        String cin = normCin(r.cin());
        if (cin != null && repo.existsByCinAndIdNot(cin, id)) throw new ApiException(HttpStatus.CONFLICT, "CIN_EXISTS");
        var res = dedup.check(r.nomFr(), r.prenomFr(), r.dateNaissance(), id, scope.of(me));
        if (!res.exact().isEmpty() && !r.confirmDuplicate()) throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE", res);
        Etablissement old = b.getEtablissement();
        String oldFiche = b.getFiche();
        apply(b, a, r, cin, me);
        if (!old.getId().equals(a.getId())) {
            history.transfer(b, old, oldFiche, a, me);
            audit.log(me.email(), "BENEFICIARY_TRANSFERRED", "Beneficiary", id, old.getId() + " -> " + a.getId());
        }
        audit.log(me.email(), "BENEFICIARY_UPDATED", "Beneficiary", id, b.getDedupKey());
        return toDto(b);
    }

    /** Soft delete: the record is archived, never physically removed. */
    @Transactional
    public void archive(AppUserPrincipal me, Long id) {
        Beneficiary b = find(id);
        requireWritable(me, b);
        b.setStatut("ARCHIVE");
        b.setCin(null);
        b.setUpdatedBy(me.email());
        audit.log(me.email(), "BENEFICIARY_ARCHIVED", "Beneficiary", id, b.getDedupKey());
    }

    // ---- helpers

    private void apply(Beneficiary b, Etablissement a, BeneficiaryRequest r, String cin, AppUserPrincipal me) {
        b.setEtablissement(a);
        b.setNomFr(Text.clean(r.nomFr()).toUpperCase());
        b.setPrenomFr(Text.clean(r.prenomFr()).toUpperCase());
        b.setNomAr(Text.clean(r.nomAr()));
        b.setPrenomAr(Text.clean(r.prenomAr()));
        b.setDateNaissance(r.dateNaissance());
        b.setSexe(r.sexe());
        b.setCin(cin);
        b.setHandicap(r.handicap());
        b.setHandicapType(Boolean.TRUE.equals(r.handicap()) ? r.handicapType() : null);
        b.setFiche(FicheCodec.appliesCape(a) ? fiches.prepareCape(a, r.ficheCape(), cin) : fiches.prepare(a, r.fiche()));
        b.setDedupKey(DedupKey.of(r.nomFr(), r.prenomFr(), r.dateNaissance()));
        b.setSearchText(Text.searchText(r.nomFr(), r.prenomFr(), r.nomAr(), r.prenomAr()));
        b.setUpdatedBy(me.email());
    }

    private void validate(BeneficiaryRequest r) {
        if (r.dateNaissance().isBefore(MIN_DOB)) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_BIRTH_DATE");
        if (Boolean.TRUE.equals(r.handicap()) && (r.handicapType() == null || !HANDICAP_TYPES.contains(r.handicapType())))
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", java.util.Map.of("handicapType", "required"));
        if (DedupKey.word(r.nomFr()).isEmpty() || DedupKey.word(r.prenomFr()).isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_FR_NAME");
        if (normCin(r.cin()) != null && !CIN.matcher(normCin(r.cin())).matches()) throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CIN");
    }

    private static String normCin(String cin) {
        if (cin == null || cin.isBlank()) return null;
        return cin.trim().toUpperCase().replaceAll("\\s+", "");
    }

    private Etablissement writableEtablissement(AppUserPrincipal me, Long id) {
        checkWritable(me);
        Etablissement e = etablissements.findWithRefs(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ETABLISSEMENT_NOT_FOUND"));
        if (!scope.of(me).sees(e)) throw new ApiException(HttpStatus.FORBIDDEN, "OUT_OF_SCOPE");
        if (!e.isActif()) throw new ApiException(HttpStatus.CONFLICT, "ETABLISSEMENT_ARCHIVED");
        // provincial CAPE accounts only register beneficiaries of CAPE centres (those run by Entraide Nationale itself, without association)
        if ((me.role() == Role.PROVINCE_CAPE || (Scope.capeEps(me) && e.getCategory() != null && ma.entraide.suivi.service.FicheCape.CODE.equals(e.getCategory().getCode()))) && !e.getAssociation().isSysteme()) throw new ApiException(HttpStatus.FORBIDDEN, "CAPE_CENTRE_ONLY");
        return e;
    }

    private Beneficiary find(Long id) {
        return repo.findById(id).filter(b -> "ACTIF".equals(b.getStatut()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"));
    }

    private void requireVisible(AppUserPrincipal me, Beneficiary b) {
        if (!scope.of(me).sees(b.getEtablissement())) throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND");
    }

    private void requireWritable(AppUserPrincipal me, Beneficiary b) {
        requireVisible(me, b);
        checkWritable(me);
    }

    private void checkWritable(AppUserPrincipal me) {
        if (!Scope.canWrite(me)) throw new ApiException(HttpStatus.FORBIDDEN, "READ_ONLY");
        if (Scope.isProvince(me) && !settings.provinceEntryOpen()) throw new ApiException(HttpStatus.FORBIDDEN, "ENTRY_FROZEN");
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s; }

    private BeneficiaryDto toDto(Beneficiary b) {
        var e = b.getEtablissement();
        var p = e.getProvince();
        return new BeneficiaryDto(b.getId(), e.getId(), e.getNomAr(), e.getAssociation().getId(), e.getAssociation().getNomAr(),
                p.getId(), p.getNomFr(), p.getNomAr(), b.getNomFr(), b.getPrenomFr(), b.getNomAr(), b.getPrenomAr(),
                b.getDateNaissance(), b.getSexe(), b.getCin(), null, FicheCodec.hasFiche(e), null, e.getCategory() == null ? null : e.getCategory().getCode(), false, null, null,
                b.getHandicap(), b.getHandicapType());
    }

    /** Same as toDto plus the fiche (single-record reads only: the list stays light). */
    private BeneficiaryDto toDtoFull(Beneficiary b, boolean suivi) {
        var d = toDto(b);
        return new BeneficiaryDto(d.id(), d.etablissementId(), d.etablissementNom(), d.associationId(), d.associationNom(), d.provinceId(),
                d.provinceNomFr(), d.provinceNomAr(), d.nomFr(), d.prenomFr(), d.nomAr(), d.prenomAr(), d.dateNaissance(), d.sexe(), d.cin(),
                FicheCodec.appliesCape(b.getEtablissement()) ? null : fiches.read(b.getFiche()), d.ficheRequise(),
                FicheCodec.appliesCape(b.getEtablissement()) ? fiches.readCape(b.getFiche()) : null, d.categoryCode(), suivi && history.hadCape(b.getId()),
                b.getOrientePar() == null ? null : b.getOrientePar().getNomAr(), b.getOrienteLe(), d.handicap(), d.handicapType());
    }
}
