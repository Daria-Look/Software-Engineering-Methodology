package ru.casebook.dims.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static ru.casebook.dims.auth.AuthController.*;

@Service
@Transactional
class AuthService implements ApplicationRunner {
    private final UserRepository users;
    private final RoleRepository roles;
    private final SessionRepository sessions;
    private final AuditService audit;
    private final BCryptPasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final String dummyHash;

    @Value("${dims.admin-password}")
    private String initialPassword;
    @Value("${dims.session-duration}")
    private Duration lifetime;

    AuthService(UserRepository users, RoleRepository roles, SessionRepository sessions, AuditService audit,
                BCryptPasswordEncoder passwords, JwtEncoder encoder, Clock clock, ApplicationEventPublisher events) {
        this.users = users;
        this.roles = roles;
        this.sessions = sessions;
        this.audit = audit;
        this.passwords = passwords;
        this.encoder = encoder;
        this.clock = clock;
        this.events = events;
        this.dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.count() > 0) return;
        if (!validPassword(initialPassword)) {
            throw new IllegalStateException("Set DIMS_ADMIN_PASSWORD for the first start (12 characters minimum, 72 bytes maximum)");
        }
        create("admin", "Администратор", Role.ADMIN, initialPassword, null);
    }

    private boolean validPassword(String value) {
        return !value.isBlank() && value.length() >= 12 && value.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    UserAccount create(String login, String fullName, Role role, String password, Long actorId) {
        if (!validPassword(password)) {
            throw ApiException.invalid("Пароль должен содержать не менее 12 символов и занимать до 72 байт");
        }
        var name = login.toLowerCase(Locale.ROOT);
        if (users.findByLogin(name).isPresent()) throw ApiException.conflict("Этот логин уже занят");
        var user = users.save(new UserAccount(name, fullName.strip(), roles.findByName(role),
                passwords.encode(password), clock.instant()));
        audit.record(actorId, "USER_CREATED", "USER", user.id(), Map.of("role", role));
        return user;
    }

    Token login(Login request) {
        var user = users.findByLogin(request.login().strip().toLowerCase(Locale.ROOT)).orElse(null);
        var password = request.password();
        if (password.getBytes(StandardCharsets.UTF_8).length > 72
                || !passwords.matches(password, user == null ? dummyHash : user.passwordHash())
                || user == null || !user.active()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "LOGIN_FAILED", "Проверьте логин и пароль или обратитесь к администратору");
        }
        var now = clock.instant();
        var session = sessions.save(new Session(user, now.plus(lifetime)));
        var claims = JwtClaimsSet.builder().issuer(SecurityConfig.ISSUER).subject(user.id().toString())
                .id(session.id().toString()).issuedAt(now).expiresAt(session.expiresAt()).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        var token = encoder.encode(JwtEncoderParameters.from(header, claims));
        audit.record(user.id(), "LOGIN", "USER", user.id());
        return new Token(token.getTokenValue(), session.expiresAt(), Account.of(user));
    }

    void logout(Actor actor) {
        sessions.deleteById(actor.sessionId());
        audit.record(actor.id(), "LOGOUT", "USER", actor.id());
        events.publishEvent(new SessionClosed(actor.id(), actor.sessionId()));
    }

    @Transactional(readOnly = true)
    Account account(Actor actor) {
        return Account.of(users.findById(actor.id()).orElseThrow(ApiException::forbidden));
    }

    Account profile(Actor actor, Profile request) {
        var user = users.findById(actor.id()).orElseThrow(ApiException::forbidden);
        user.checkVersion(request.version());
        var login = request.login().toLowerCase(Locale.ROOT);
        if (users.existsByLoginAndIdNot(login, actor.id())) throw ApiException.conflict("Этот логин уже занят");
        user.updateProfile(login, request.fullName().strip(), request.officeAddress(), request.jobTitle());
        audit.record(actor.id(), "PROFILE_UPDATED", "USER", actor.id());
        users.flush();
        return Account.of(user);
    }

    void revoke(long userId) {
        sessions.revoke(userId);
        events.publishEvent(new SessionClosed(userId, null));
    }

    @Scheduled(fixedDelay = 3600000)
    public void expireSessions() {
        sessions.removeExpired(clock.instant());
    }
}
