package ru.casebook.dims.materials;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.casebook.dims.auth.Actor;

@RestController
@RequestMapping("/api/cases/{caseId}/materials")
class MaterialController {
    private final MaterialService service;

    MaterialController(MaterialService service) {
        this.service = service;
    }

    record Saved(long id) {}

    @GetMapping
    Materials list(@AuthenticationPrincipal Actor actor, @PathVariable long caseId) {
        return service.load(actor, caseId);
    }

    @PostMapping("/people")
    @ResponseStatus(HttpStatus.CREATED)
    Saved addPerson(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                    @Valid @RequestBody Materials.PersonInput input) {
        return new Saved(service.person(actor, caseId, null, input));
    }

    @PutMapping("/people/{id}")
    Saved person(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @PathVariable long id,
                 @Valid @RequestBody Materials.PersonInput input) {
        return new Saved(service.person(actor, caseId, id, input));
    }

    @PostMapping("/scenes")
    @ResponseStatus(HttpStatus.CREATED)
    Saved addScene(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                   @Valid @RequestBody Materials.SceneInput input) {
        return new Saved(service.scene(actor, caseId, null, input));
    }

    @PutMapping("/scenes/{id}")
    Saved scene(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @PathVariable long id,
                @Valid @RequestBody Materials.SceneInput input) {
        return new Saved(service.scene(actor, caseId, id, input));
    }

    @PostMapping("/interviews")
    @ResponseStatus(HttpStatus.CREATED)
    Saved addInterview(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                       @Valid @RequestBody Materials.InterviewInput input) {
        return new Saved(service.interview(actor, caseId, null, input));
    }

    @PutMapping("/interviews/{id}")
    Saved interview(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @PathVariable long id,
                    @Valid @RequestBody Materials.InterviewInput input) {
        return new Saved(service.interview(actor, caseId, id, input));
    }
}
