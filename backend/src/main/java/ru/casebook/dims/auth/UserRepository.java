package ru.casebook.dims.auth;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserAccount, Long> {
    @EntityGraph(attributePaths = "accountRole")
    Optional<UserAccount> findByLogin(String login);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserAccount u where u.id = :id")
    Optional<UserAccount> lock(long id);

    boolean existsByLoginAndIdNot(String login, long id);

    @EntityGraph(attributePaths = "accountRole")
    List<UserAccount> findByStatusOrderByFullName(UserAccount.Status status);

    @EntityGraph(attributePaths = "accountRole")
    @Query("""
            select u from UserAccount u where
                (:role is null or u.accountRole.name = :role)
                and (:status is null or u.status = :status)
                and (locate(lower(:q), lower(u.fullName)) > 0 or locate(lower(:q), u.login) > 0)
            order by u.fullName, u.id
            """)
    Page<UserAccount> search(String q, Role role, UserAccount.Status status, Pageable pageable);
}
