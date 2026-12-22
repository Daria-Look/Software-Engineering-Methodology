package ru.casebook.dims.graph;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.casebook.dims.auth.Actor;

import java.util.List;

@RestController
@RequestMapping("/api/cases/{caseId}")
class GraphController {
    private final RelationshipGraphService service;

    GraphController(RelationshipGraphService service) {
        this.service = service;
    }

    @GetMapping("/graph")
    Graph graph(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                @RequestParam(required = false) Graph.Type type,
                @RequestParam(defaultValue = "") @Size(max = 250) String q,
                @RequestParam(defaultValue = "0") int page) {
        return service.view(actor, caseId, type, q, page);
    }

    @GetMapping("/graph/scene-matches")
    List<GraphRepository.SceneMatch> sceneMatches(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                                                  @RequestParam long evidenceId) {
        return service.sceneMatches(actor, caseId, evidenceId);
    }

    @GetMapping("/hypotheses")
    Graph.Analysis analysis(@AuthenticationPrincipal Actor actor, @PathVariable long caseId) {
        return service.analysis(actor, caseId);
    }

    @PostMapping("/graph")
    Graph.Analysis save(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                        @Valid @RequestBody Graph.Command command) {
        return service.save(actor, caseId, command);
    }
}
