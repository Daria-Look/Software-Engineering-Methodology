package ru.casebook.dims.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;

interface NotificationRepository extends JpaRepository<Notification, Long> {
    String VISIBLE = """
            n.userId = :userId and (n.caseId is null or exists (
                select 1 from CaseMember m where m.id.userId = :userId and m.id.caseId = n.caseId
            ))
            """;

    @Query("select n from Notification n where " + VISIBLE + " order by n.id desc")
    Page<Notification> visible(long userId, Pageable page);

    @Query("select count(n) from Notification n where " + VISIBLE + " and n.readAt is null")
    long unread(long userId);

    @Modifying
    @Query("""
            update Notification n set n.readAt = :now, n.deliveredAt = coalesce(n.deliveredAt, :now)
            where n.readAt is null and (:id is null or n.id = :id) and
            """ + VISIBLE)
    void markRead(long userId, Long id, Instant now);
}
