package ru.casebook.dims.auth;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

interface SessionRepository extends JpaRepository<Session, UUID> {
    @EntityGraph(attributePaths = {"user", "user.accountRole"})
    Optional<Session> findByIdAndExpiresAtAfter(UUID id, Instant now);

    @Modifying
    @Query("delete from Session s where s.user.id = :userId")
    void revoke(long userId);

    @Modifying
    @Query("delete from Session s where s.expiresAt <= :now")
    void removeExpired(Instant now);
}
