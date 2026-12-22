package ru.casebook.dims.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.casebook.dims.api.PageResult;

import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/admin")
class UserController {
    private final UserService service;

    UserController(UserService service) {
        this.service = service;
    }

    record Create(@NotBlank @Size(max = 250) String fullName,
                  @NotBlank @Pattern(regexp = "[a-zA-Z0-9._-]{3,120}", message = "Укажите логин латиницей, от 3 до 120 символов") String login,
                  @NotBlank @Size(min = 12, max = 72) String password,
                  @NotNull Role role, @NotNull Set<@NotNull @Positive Long> caseIds) {}
    record Access(@NotNull Role role, @NotNull Set<@NotNull @Positive Long> caseIds, @NotNull Long version) {}
    record Row(long id, String login, String fullName, Role role, UserAccount.Status status, long version) {
        static Row of(UserAccount user) {
            return new Row(user.id(), user.login(), user.fullName(), user.role(), user.status(), user.version());
        }
    }
    record Details(Row user, String jobTitle, String officeAddress, Set<Long> caseIds) {}
    record Option(long id, String title, String number) {}

    @GetMapping("/users")
    PageResult<Row> users(@RequestParam(defaultValue = "") @Size(max = 250) String q,
                          @RequestParam(required = false) Role role,
                          @RequestParam(required = false) UserAccount.Status status,
                          @RequestParam(defaultValue = "0") int page,
                          @RequestParam(defaultValue = "20") int size) {
        return service.search(q, role, status, page, size);
    }

    @GetMapping("/users/{id}")
    Details user(@PathVariable long id) {
        return service.details(id);
    }

    @GetMapping("/cases")
    List<Option> cases() {
        return service.directory();
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    Details create(@AuthenticationPrincipal Actor actor, @RequestBody @Valid Create input) {
        return service.create(actor, input);
    }

    @PutMapping("/users/{id}/access")
    Details access(@AuthenticationPrincipal Actor actor, @PathVariable long id, @RequestBody @Valid Access input) {
        return service.assign(actor, id, input);
    }

    @DeleteMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void block(@AuthenticationPrincipal Actor actor, @PathVariable long id, @RequestParam long version) {
        service.block(actor, id, version);
    }
}
