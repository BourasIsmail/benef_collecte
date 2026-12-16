package ma.entraide.suivi.web;

import ma.entraide.suivi.security.AppUserPrincipal;
import ma.entraide.suivi.service.PersonnelService;
import ma.entraide.suivi.service.PersonnelService.PersonnelDto;
import ma.entraide.suivi.service.PersonnelService.PersonnelRequest;
import ma.entraide.suivi.suivirh.SuiviRhDtos.*;
import ma.entraide.suivi.suivirh.SuiviRhService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

public class PersonnelControllers {
    @RestController @RequestMapping("/api/personnel")
    public static class Personnel {
        private final PersonnelService service;
        public Personnel(PersonnelService service) { this.service = service; }

        @GetMapping
        public List<PersonnelDto> list(@AuthenticationPrincipal AppUserPrincipal me, @RequestParam(required = false) String q, @RequestParam(required = false) Long etablissementId,
                                       @RequestParam(required = false) Long provinceId, @RequestParam(required = false) String categorie, @RequestParam(required = false) String type) {
            return service.list(me, q, etablissementId, provinceId, categorie, type);
        }
        @GetMapping("/{id}") public PersonnelDto get(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) { return service.get(me, id); }
        @PostMapping public PersonnelDto create(@AuthenticationPrincipal AppUserPrincipal me, @RequestBody PersonnelRequest r) { return service.create(me, r); }
        @PutMapping("/{id}") public PersonnelDto update(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id, @RequestBody PersonnelRequest r) { return service.update(me, id, r); }
        @DeleteMapping("/{id}") public void delete(@AuthenticationPrincipal AppUserPrincipal me, @PathVariable Long id) { service.delete(me, id); }
    }

    /** Read-only SUIVI RH: the browser never talks to it, only to these endpoints. Regions stay read-only. */
    @RestController @RequestMapping("/api/suivi-rh")
    @PreAuthorize("hasAnyRole('ADMIN','ADMIN_EPS','ADMIN_CAPE','PROVINCE','PROVINCE_EPS','PROVINCE_CAPE')")
    public static class SuiviRh {
        private final SuiviRhService service;
        public SuiviRh(SuiviRhService service) { this.service = service; }

        @GetMapping("/status") public Status status() { return new Status(service.configured()); }
        @GetMapping("/provinces") public List<Province> provinces() { return service.provinces(); }
        @GetMapping("/persons") public List<Person> persons(@RequestParam long provinceId) { return service.persons(provinceId); }
        @PostMapping("/import") public ImportResult importPersons(@AuthenticationPrincipal AppUserPrincipal me, @RequestBody ImportRequest r) { return service.importPersons(me, r); }
    }
}
