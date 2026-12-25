package ru.casebook.dims.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;

class AuthServiceTest {
    private final UserRepository users = mock();
    private final RoleRepository roles = mock();
    private final SessionRepository sessions = mock();
    private final AuditService audit = mock();
    private final BCryptPasswordEncoder passwords = mock();
    private final JwtEncoder encoder = mock();
    private final ApplicationEventPublisher events = mock();
    private final AuthService auth = new AuthService(users, roles, sessions, audit, passwords, encoder, CLOCK, events);
    private final String password = UUID.randomUUID().toString();

    @BeforeEach
    void configure() {
        ReflectionTestUtils.setField(auth, "lifetime", Duration.ofHours(8));
        ReflectionTestUtils.setField(auth, "initialPassword", password);
    }

    @Test
    void initializesOnlyAnEmptyRegistryAndDoesNotSaveThePasswordItself() {
        when(users.count()).thenReturn(0L, 1L);
        when(passwords.encode(password)).thenReturn("encoded");
        when(users.save(any())).thenAnswer(call -> persisted(call.getArgument(0, UserAccount.class), 7));
        auth.run(null);
        auth.run(null);
        verify(roles).findByName(Role.ADMIN);
        verify(users).save(argThat(user -> user.login().equals("admin") && user.passwordHash().equals("encoded")));
        verify(audit).record(isNull(), eq("USER_CREATED"), eq("USER"), eq(7L), anyMap());
    }

    @Test
    void invalidInitialPasswordStopsStartupBeforeCreatingTheFirstAccount() {
        ReflectionTestUtils.setField(auth, "initialPassword", "");
        assertThatThrownBy(() -> auth.run(null)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> auth.create("name", "Имя", Role.AGENT, "Я".repeat(37), 1L))
                .isInstanceOf(ApiException.class);
        verify(users, never()).save(any());
    }

    @Test
    void updatesOnlyTheCurrentProfileAndRejectsAnOccupiedLogin() {
        var actor = actor(7, Role.DETECTIVE);
        AccountRole role = mock();
        when(role.name()).thenReturn(Role.DETECTIVE);
        var user = persisted(new UserAccount("one", "Иван", role, "encoded", NOW), 7);
        when(users.findById(7L)).thenReturn(Optional.of(user));
        var profile = new AuthController.Profile(" Иван Петров ", "PETROV", "Кабинет 9", "Детектив", 0L);
        when(users.existsByLoginAndIdNot("petrov", 7L)).thenReturn(true, false);
        assertThatThrownBy(() -> auth.profile(actor, profile)).hasMessageContaining("занят");
        assertThat(auth.account(actor).login()).isEqualTo("one");
        verifyNoInteractions(audit);

        var changed = auth.profile(actor, profile);
        assertThat(auth.account(actor)).isEqualTo(changed);
        assertThat(changed.login()).isEqualTo("petrov");
        assertThat(changed.fullName()).isEqualTo("Иван Петров");
        assertThat(changed.officeAddress()).isEqualTo("Кабинет 9");
        assertThat(changed.role()).isEqualTo(Role.DETECTIVE);
        verify(audit, only()).record(7L, "PROFILE_UPDATED", "USER", 7L);
        assertThatThrownBy(() -> auth.account(actor(99, Role.AGENT))).isInstanceOf(ApiException.class);
    }

    @Test
    void loginNormalizesTheNameAndSignsTheNewSessionWithItsOwnExpiry() {
        AccountRole role = mock();
        when(role.name()).thenReturn(Role.DETECTIVE);
        var user = persisted(new UserAccount("one", "Иван", role, "encoded", NOW), 7);
        when(users.findByLogin("one")).thenReturn(Optional.of(user));
        when(passwords.matches(password, "encoded")).thenReturn(true);
        when(sessions.save(any())).thenAnswer(call -> {
            Session saved = call.getArgument(0);
            saved.generateId();
            return saved;
        });
        Jwt jwt = mock();
        when(jwt.getTokenValue()).thenReturn("issued");
        when(encoder.encode(any())).thenReturn(jwt);
        var token = auth.login(new AuthController.Login(" ONE ", password));
        assertThat(token.user().id()).isEqualTo(7);
        assertThat(token.token()).isEqualTo("issued");
        assertThat(token.expiresAt()).isEqualTo(NOW.plusSeconds(28800));
        verify(encoder).encode(argThat(p -> p.getClaims().getExpiresAt().equals(token.expiresAt())
                && p.getClaims().getSubject().equals("7")));
        verify(audit).record(7L, "LOGIN", "USER", 7L);
    }

    @Test
    void aBlockedUserAndAnUnknownLoginDoNotOpenSessions() {
        var user = persisted(new UserAccount("one", "Иван", mock(), "encoded", NOW), 7);
        user.block();
        when(users.findByLogin("one")).thenReturn(Optional.of(user));
        when(passwords.matches(password, "encoded")).thenReturn(true);
        assertThatThrownBy(() -> auth.login(new AuthController.Login("one", password))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> auth.login(new AuthController.Login("other", password))).isInstanceOf(ApiException.class);
        verifyNoInteractions(sessions, encoder, events);
    }

    @Test
    void logoutClosesOnlyTheCurrentSessionAndRevocationClosesAllOfThem() {
        var actor = actor(7, Role.AGENT);
        auth.logout(actor);
        verify(sessions).deleteById(actor.sessionId());
        verify(events).publishEvent(new SessionClosed(7, actor.sessionId()));
        auth.revoke(7);
        verify(sessions).revoke(7);
        verify(events).publishEvent(new SessionClosed(7, null));
    }

    @Test
    void expirationUsesTheClockAndPropagatesPersistenceFailures() {
        auth.expireSessions();
        verify(sessions).removeExpired(NOW);
        doThrow(new IllegalStateException()).when(sessions).removeExpired(NOW);
        assertThatThrownBy(auth::expireSessions).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(events);
    }
}
