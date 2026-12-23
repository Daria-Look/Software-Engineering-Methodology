package ru.casebook.dims.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest(showSql = false, properties = {
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class SessionRepositoryTest {
    private static final Instant NOW = Instant.parse("2026-04-04T12:00:00Z");
    @Autowired SessionRepository sessions;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired JdbcTemplate db;
    private UserAccount detective;

    @BeforeEach
    void setUp() {
        db.update("insert into roles (id, name) values (1, 'DETECTIVE')");
        detective = user("holmes");
    }

    private UserAccount user(String login) {
        return users.saveAndFlush(new UserAccount(login, login, roles.findByName(Role.DETECTIVE), "unused", NOW));
    }

    @Test
    void expiresAtTheBoundaryAndKeepsLaterSessions() {
        var expired = sessions.save(new Session(detective, NOW));
        var active = sessions.saveAndFlush(new Session(detective, NOW.plusSeconds(1)));
        assertThat(sessions.findByIdAndExpiresAtAfter(expired.id(), NOW)).isEmpty();
        assertThat(sessions.findByIdAndExpiresAtAfter(active.id(), NOW)).isPresent();

        sessions.removeExpired(NOW);
        assertThat(sessions.findAll()).extracting(Session::id).containsExactly(active.id());
    }

    @Test
    void revocationClosesAllSessionsOfOneAccountOnly() {
        var end = NOW.plusSeconds(60);
        sessions.save(new Session(detective, end));
        sessions.save(new Session(detective, end));
        var other = sessions.saveAndFlush(new Session(user("dupont"), end));
        sessions.revoke(detective.id());
        assertThat(sessions.findAll()).extracting(Session::id).containsExactly(other.id());
    }

    @Test
    void staleProfileCannotUndoAnAccountChange() {
        db.update("update users set status = 'BLOCKED', version = version + 1 where id = ?", detective.id());
        detective.updateProfile("holmes", "Шерлок Холмс", null, null);
        assertThatThrownBy(users::flush).isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }
}
