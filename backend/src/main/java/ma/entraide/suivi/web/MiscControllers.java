package ma.entraide.suivi.web;

import ma.entraide.suivi.domain.AuditLog;
import ma.entraide.suivi.repo.AuditLogRepository;
import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.service.AnomalyService;
import ma.entraide.suivi.service.SettingsService;
import ma.entraide.suivi.service.StatsService;
import ma.entraide.suivi.service.UserService;
import ma.entraide.suivi.web.Dtos.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import ma.entraide.suivi.service.SuiviService;
import ma.entraide.suivi.service.SuiviType;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

public class MiscControllers {
    private MiscControllers() {}

    @RestController @RequestMapping("/api/stats")
    public static class StatsController {
        private final StatsService stats;
        public StatsController(StatsService stats) { this.stats = stats; }
        @GetMapping public Stats get(@AuthenticationPrincipal AppUserPrincipal me) { return stats.compute(me); }
    }

    @RestController @RequestMapping("/api/anomalies")
    public static class AnomalyController {
        private final AnomalyService anomalies;
        public AnomalyController(AnomalyService anomalies) { this.anomalies = anomalies; }
        @GetMapping public AnomalyReport get(@AuthenticationPrincipal AppUserPrincipal me, @RequestParam(defaultValue = "10") int limit) {
            return anomalies.report(me, Math.min(Math.max(limit, 0), 5000));
        }
    }

    @RestController @RequestMapping("/api")
    public static class SuiviController {
        private final SuiviService suivi;
        private final ma.entraide.suivi.service.HistoryService history;
        public SuiviController(SuiviService suivi, ma.entraide.suivi.service.HistoryService history) { this.suivi = suivi; this.history = history; }

        @GetMapping("/beneficiaries/{id}/history")
        public List<AssignmentDto> history(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) { return history.history(me, id); }

        private static SuiviType type(String t) {
            try { return SuiviType.valueOf(t.toUpperCase()); } catch (IllegalArgumentException e) { throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND"); }
        }

        @GetMapping("/beneficiaries/{id}/prestation-options")
        public java.util.List<SuiviService.EtabOption> prestationOptions(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) { return suivi.prestationOptions(me, id); }
        @GetMapping("/beneficiaries/{id}/orientation-options")
        public java.util.List<SuiviService.EtabOption> orientationOptions(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) { return suivi.orientationOptions(me, id); }
        @GetMapping("/beneficiaries/{id}/suivi")
        public Map<String, Long> counts(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) { return suivi.counts(me, id); }
        @GetMapping("/beneficiaries/{id}/suivi/{type}")
        public List<SuiviEntryDto> list(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, @PathVariable String type) { return suivi.list(me, id, type(type)); }
        @PostMapping("/beneficiaries/{id}/suivi/{type}")
        public SuiviEntryDto create(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, @PathVariable String type, @RequestBody SuiviRequest r) { return suivi.create(me, id, type(type), r); }
        @PutMapping("/suivi/{entryId}")
        public SuiviEntryDto update(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long entryId, @RequestBody SuiviRequest r) { return suivi.update(me, entryId, r); }
        @DeleteMapping("/suivi/{entryId}")
        public void delete(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long entryId) { suivi.delete(me, entryId); }
        @PostMapping(value = "/suivi/{entryId}/files", consumes = "multipart/form-data")
        public SuiviFileDto upload(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long entryId, @RequestPart("file") MultipartFile file) { return suivi.addFile(me, entryId, file); }
        @DeleteMapping("/suivi/files/{fileId}")
        public void deleteFile(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long fileId) { suivi.deleteFile(me, fileId); }
        @GetMapping("/suivi/files/{fileId}")
        public ResponseEntity<Resource> download(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long fileId) {
            var d = suivi.download(me, fileId);
            if (!Files.isReadable(d.path())) throw new ApiException(HttpStatus.NOT_FOUND, "FILE_MISSING");
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(d.name(), StandardCharsets.UTF_8).build().toString())
                    .header("X-Content-Type-Options", "nosniff")
                    .header(HttpHeaders.CACHE_CONTROL, "no-store")
                    .contentType(MediaType.parseMediaType(d.contentType()))
                    .contentLength(d.size())
                    .body(new FileSystemResource(d.path()));
        }
    }

    @RestController @RequestMapping("/api/orientations")
    public static class OrientationController {
        private final ma.entraide.suivi.service.OrientationService orientations;
        public OrientationController(ma.entraide.suivi.service.OrientationService orientations) { this.orientations = orientations; }
        @GetMapping public List<ma.entraide.suivi.service.OrientationService.Item> inbox(@AuthenticationPrincipal AppUserPrincipal me, @RequestParam(required = false) String statut) { return orientations.inbox(me, statut); }
        @GetMapping("/count") public Map<String, Long> count(@AuthenticationPrincipal AppUserPrincipal me) { return Map.of("pending", orientations.pending(me)); }
        @PostMapping("/{entryId}/decision")
        public ma.entraide.suivi.service.OrientationService.Item decide(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long entryId, @RequestBody ma.entraide.suivi.service.OrientationService.Decision d) { return orientations.decide(me, entryId, d); }
    }

    @RestController @RequestMapping("/api/users") @PreAuthorize("hasRole('ADMIN')")
    public static class UserController {
        private final UserService users;
        public UserController(UserService users) { this.users = users; }
        @GetMapping public List<UserDto> list() { return users.list(); }
        @PostMapping("/{id}/reset-password")
        public void reset(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) { users.resetPassword(me, id); }
        @PutMapping("/{id}/enabled")
        public void enabled(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, @RequestBody EnabledRequest r) { users.setEnabled(me, id, r.enabled()); }
    }

    @RestController @RequestMapping("/api/settings") @PreAuthorize("hasRole('ADMIN')")
    public static class SettingsController {
        private final SettingsService settings;
        public SettingsController(SettingsService settings) { this.settings = settings; }
        @GetMapping("/province-entry") public EntryState get() { return new EntryState(settings.provinceEntryOpen()); }
        @PutMapping("/province-entry")
        public EntryState set(@AuthenticationPrincipal AppUserPrincipal me, @RequestBody EntryState r) {
            settings.setProvinceEntryOpen(me, r.open());
            return new EntryState(settings.provinceEntryOpen());
        }
    }

    @RestController @RequestMapping("/api/audit") @PreAuthorize("hasRole('ADMIN')")
    public static class AuditController {
        private final AuditLogRepository repo;
        public AuditController(AuditLogRepository repo) { this.repo = repo; }
        @GetMapping
        public PageDto<AuditDto> list(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
                                      @RequestParam(required = false) String action, @RequestParam(required = false) String user,
                                      @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate from,
                                      @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate to) {
            var f = (from == null ? java.time.LocalDate.of(2000, 1, 1) : from).atStartOfDay();
            var t = (to == null ? java.time.LocalDate.of(2100, 1, 1) : to.plusDays(1)).atStartOfDay();
            var p = repo.search(action == null || action.isBlank() ? null : action, user == null || user.isBlank() ? null : user.trim(), f, t,
                    PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200)));
            return new PageDto<>(p.getContent().stream().map(MiscControllers::toDto).toList(), p.getTotalElements(), p.getNumber(), p.getSize());
        }

        @GetMapping("/actions")
        public List<String> actions() { return repo.actions(); }
    }

    static AuditDto toDto(AuditLog l) {
        return new AuditDto(l.getId(), l.getAt(), l.getUserEmail(), l.getAction(), l.getEntity(), l.getEntityId(), l.getDetails());
    }
}
