package ru.casebook.dims.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;

interface NotificationRepository extends JpaRepository<Notification, Long> {
    Page<Notification> findByUserIdOrderByIdDesc(long userId, Pageable page);

    long countByUserIdAndReadAtIsNull(long userId);

    @Modifying
    @Query("""
            update Notification n set n.readAt = :now, n.deliveredAt = coalesce(n.deliveredAt, :now)
            where n.userId = :userId and n.readAt is null and (:id is null or n.id = :id)
            """)
    void markRead(long userId, Long id, Instant now);
}
