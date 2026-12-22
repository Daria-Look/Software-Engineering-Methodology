package ru.casebook.dims.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    private final AuthService auth;

    AuthController(AuthService auth) {
        this.auth = auth;
    }

    record Login(@NotBlank @Size(max = 120) String login, @NotBlank @Size(max = 72) String password) {}
    record Profile(@NotBlank @Size(max = 250) String fullName,
                   @NotBlank @Pattern(regexp = "[a-zA-Z0-9._-]{3,120}", message = "От 3 до 120 латинских букв, цифр, точек, дефисов или подчёркиваний") String login,
                   @Size(max = 300) String officeAddress, @Size(max = 120) String jobTitle, @NotNull Long version) {}
    record Account(long id, String login, String fullName, Role role, String officeAddress, String jobTitle, long version) {
        static Account of(UserAccount user) {
            return new Account(user.id(), user.login(), user.fullName(), user.role(), user.officeAddress(),
                    user.jobTitle(), user.version());
        }
    }
    record Token(String token, Instant expiresAt, Account user) {}

    @PostMapping("/login")
    Token login(@Valid @RequestBody Login request) {
        return auth.login(request);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@AuthenticationPrincipal Actor actor) {
        auth.logout(actor);
    }

    @GetMapping("/me")
    Account account(@AuthenticationPrincipal Actor actor) {
        return auth.account(actor);
    }

    @PutMapping("/me")
    Account update(@AuthenticationPrincipal Actor actor, @RequestBody @Valid Profile request) {
        return auth.profile(actor, request);
    }
}
