package ru.casebook.dims.cases;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.casebook.dims.api.PageResult;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.Role;
import ru.casebook.dims.auth.UserAccount;
import ru.casebook.dims.domain.Priority;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/cases")
class CaseController {
    private final CaseService service;

    CaseController(CaseService service) {
        this.service = service;
    }

    record Employee(long id, String fullName, Role role, boolean active) {
        static Employee of(UserAccount user) {
            return new Employee(user.id(), user.fullName(), user.role(), user.active());
        }
    }
    record Row(long id, String number, String title, CaseFile.Status status, Priority priority, Instant openedAt,
               Employee responsible, String category) {}
    sealed interface CaseView permits Detail, FieldBrief {}
    record FieldBrief(long id, String number, String title, CaseFile.Status status, Priority priority,
                      Instant openedAt, String description) implements CaseView {}
    record Detail(Row summary, String description, long createdBy, Instant closedAt, Long closedBy,
                  long version, List<Employee> members, long openTasks, long openLabs,
                  long taskCount, long labCount, long evidenceCount) implements CaseView {}
    record Registry(PageResult<Row> cases, Map<String, Long> totals) {}
    record SearchResult(long caseId, String caseNumber, String caseTitle, String kind, long id,
                        String label, String excerpt, boolean related) {}
    record StatusChange(@NotNull CaseFile.Status status, @NotNull Long version, boolean confirmPending) {}

    @GetMapping
    Registry list(@AuthenticationPrincipal Actor actor,
                  @RequestParam(defaultValue = "") @Size(max = 250) String q,
                  @RequestParam(required = false) Priority priority,
                  @RequestParam(required = false) Long owner,
                  @RequestParam(required = false) CaseFile.Status status,
                  @RequestParam(defaultValue = "0") int page,
                  @RequestParam(defaultValue = "20") int size) {
        return service.list(actor, q, priority, owner, status, page, size);
    }

    @GetMapping("/search")
    PageResult<SearchResult> search(@AuthenticationPrincipal Actor actor,
                                    @RequestParam @NotBlank @Size(max = 250) String q,
                                    @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        return service.search(actor, q, page, size);
    }

    @GetMapping("/owners")
    List<Employee> owners(@AuthenticationPrincipal Actor actor) {
        return service.owners(actor);
    }

    @GetMapping("/staff")
    List<Employee> staff(@AuthenticationPrincipal Actor actor) {
        return service.staff(actor);
    }

    @GetMapping("/{id}")
    CaseView get(@AuthenticationPrincipal Actor actor, @PathVariable long id) {
        return service.get(actor, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Detail create(@AuthenticationPrincipal Actor actor, @Valid @RequestBody CaseRequest request) {
        return service.create(actor, request);
    }

    @PutMapping("/{id}")
    Detail update(@AuthenticationPrincipal Actor actor, @PathVariable long id, @Valid @RequestBody CaseRequest request) {
        return service.update(actor, id, request);
    }

    @PutMapping("/{id}/status")
    Detail transition(@AuthenticationPrincipal Actor actor, @PathVariable long id, @Valid @RequestBody StatusChange request) {
        return service.transition(actor, id, request);
    }
}
