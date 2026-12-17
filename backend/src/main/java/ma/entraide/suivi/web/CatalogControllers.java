package ma.entraide.suivi.web;

import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.service.CatalogService;
import ma.entraide.suivi.service.CatalogService.*;
import ma.entraide.suivi.service.EtabExtrasService;
import ma.entraide.suivi.service.EtabExtrasService.*;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

public class CatalogControllers {
    /** Programmes and prestations: everybody reads (active ones), the ADMIN manages. */
    @RestController @RequestMapping("/api")
    public static class Catalog {
        private final CatalogService catalog;
        public Catalog(CatalogService catalog) { this.catalog = catalog; }

        @GetMapping("/programmes")
        public List<ProgrammeDto> list(@AuthenticationPrincipal AppUserPrincipal me, @RequestParam(required = false) Long categoryId,
                                       @RequestParam(defaultValue = "false") boolean includeInactive) {
            return catalog.list(me, categoryId, includeInactive && (me.role() == ma.entraide.suivi.domain.Role.ADMIN || me.role() == ma.entraide.suivi.domain.Role.ADMIN_EPS || me.role() == ma.entraide.suivi.domain.Role.ADMIN_CAPE));
        }
        @PostMapping("/programmes")
        public ProgrammeDto createProgramme(@AuthenticationPrincipal AppUserPrincipal me, @RequestBody ProgrammeRequest r) { return catalog.createProgramme(me, r); }
        @PutMapping("/programmes/{id}")
        public void updateProgramme(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, @RequestBody ProgrammeRequest r) { catalog.updateProgramme(me, id, r); }
        @DeleteMapping("/programmes/{id}")
        public void deleteProgramme(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) { catalog.deleteProgramme(me, id); }
        @PostMapping("/prestations")
        public PrestationDto createPrestation(@AuthenticationPrincipal AppUserPrincipal me, @RequestBody PrestationRequest r) { return catalog.createPrestation(me, r); }
        @PutMapping("/prestations/{id}")
        public void updatePrestation(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, @RequestBody PrestationRequest r) { catalog.updatePrestation(me, id, r); }
        @DeleteMapping("/prestations/{id}")
        public void deletePrestation(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) { catalog.deletePrestation(me, id); }
    }

    /** Subventions and audits of an établissement. */
    @RestController @RequestMapping("/api")
    public static class Extras {
        private final EtabExtrasService extras;
        public Extras(EtabExtrasService extras) { this.extras = extras; }

        @GetMapping("/etablissements/{id}/subventions")
        public List<SubventionDto> subventions(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) { return extras.subventions(me, id); }
        @PostMapping("/etablissements/{id}/subventions")
        public void createSubvention(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, @RequestBody SubventionRequest r) { extras.createSubvention(me, id, r); }
        @PutMapping("/subventions/{id}")
        public void updateSubvention(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, @RequestBody SubventionRequest r) { extras.updateSubvention(me, id, r); }
        @DeleteMapping("/subventions/{id}")
        public void deleteSubvention(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) { extras.deleteSubvention(me, id); }

        @GetMapping("/etablissements/{id}/audits")
        public List<AuditDto> audits(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) { return extras.audits(me, id); }
        @PostMapping("/etablissements/{id}/audits")
        public Map<String, Long> createAudit(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, @RequestBody AuditRequest r) { return Map.of("id", extras.createAudit(me, id, r)); }
        @PutMapping("/etab-audits/{id}")
        public void updateAudit(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, @RequestBody AuditRequest r) { extras.updateAudit(me, id, r); }
        @DeleteMapping("/etab-audits/{id}")
        public void deleteAudit(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) { extras.deleteAudit(me, id); }
        @PostMapping(value = "/etab-audits/{id}/files", consumes = "multipart/form-data")
        public AuditFileDto upload(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, @RequestPart("file") MultipartFile file) { return extras.addAuditFile(me, id, file); }
        @DeleteMapping("/etab-audits/files/{fileId}")
        public void deleteFile(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long fileId) { extras.deleteAuditFile(me, fileId); }
        @GetMapping("/etab-audits/files/{fileId}")
        public ResponseEntity<Resource> download(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long fileId) {
            var d = extras.downloadAuditFile(me, fileId);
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
}
