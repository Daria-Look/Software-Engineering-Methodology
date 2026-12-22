package ru.casebook.dims.cases;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import ru.casebook.dims.auth.UserAccount;

import java.util.List;
import java.util.Set;

interface MemberRepository extends JpaRepository<CaseMember, CaseMember.Key> {
    @Query("""
            select u from UserAccount u join fetch u.accountRole
            join CaseMember m on m.id.userId = u.id where m.id.caseId = :caseId order by u.fullName
            """)
    List<UserAccount> members(long caseId);

    @Query("select m.id.caseId from CaseMember m where m.id.userId = :userId")
    Set<Long> grants(long userId);
}
