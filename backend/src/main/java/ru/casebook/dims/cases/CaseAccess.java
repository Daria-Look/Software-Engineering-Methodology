package ru.casebook.dims.cases;

import org.springframework.stereotype.Service;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.Role;
import ru.casebook.dims.auth.UserAccount;
import ru.casebook.dims.auth.UserRepository;

import java.time.Clock;
import java.util.*;

@Service
public class CaseAccess {
    private final CaseRepository cases;
    private final MemberRepository membership;
    private final UserRepository users;
    private final Clock clock;

    CaseAccess(CaseRepository cases, MemberRepository membership, UserRepository users, Clock clock) {
        this.cases = cases;
        this.membership = membership;
        this.users = users;
        this.clock = clock;
    }

    public CaseFile read(Actor actor, long caseId) {
        checkMember(actor, caseId);
        return cases.findById(caseId).orElseThrow(() -> ApiException.missing("Дело не найдено"));
    }

    public CaseFile edit(Actor actor, long caseId) {
        var file = lock(actor, caseId);
        file.checkOpen();
        return file;
    }

    public CaseFile lock(Actor actor, long caseId) {
        var file = cases.lock(caseId).orElseThrow(() -> ApiException.missing("Дело не найдено"));
        checkMember(actor, caseId);
        return file;
    }

    public boolean hasAccess(long userId, long caseId) {
        return membership.existsById(new CaseMember.Key(caseId, userId));
    }

    private void checkMember(Actor actor, long caseId) {
        if (actor.role() == Role.ADMIN || !hasAccess(actor.id(), caseId)) {
            throw ApiException.missing("Дело не найдено");
        }
    }

    public List<UserAccount> members(long caseId) {
        return membership.members(caseId);
    }

    public List<UserAccount> active(long caseId, Role... allowed) {
        var roles = Set.of(allowed);
        return members(caseId).stream().filter(UserAccount::active).filter(u -> roles.contains(u.role())).toList();
    }

    public Set<Long> grants(long userId) {
        return membership.grants(userId);
    }

    public UserAccount user(long userId) {
        return users.findById(userId).orElseThrow(() -> ApiException.invalid("Пользователь не найден"));
    }

    public UserAccount participant(long caseId, long userId, Role... allowed) {
        var user = user(userId);
        if (!user.active() || !hasAccess(userId, caseId) || !Set.of(allowed).contains(user.role())) {
            throw ApiException.invalid("У сотрудника нет допуска к делу или подходящей роли");
        }
        return user;
    }

    void grant(long caseId, long userId, long actorId) {
        if (!hasAccess(userId, caseId)) {
            membership.save(new CaseMember(caseId, userId, actorId, clock.instant()));
        }
    }

    public void replaceGrants(Actor admin, long userId, Set<Long> caseIds) {
        admin.require(Role.ADMIN);
        var previous = grants(userId);
        var affected = new TreeSet<>(previous);
        affected.addAll(caseIds);
        for (long caseId : affected) {
            if (previous.contains(caseId) == caseIds.contains(caseId)) continue;
            cases.lock(caseId).orElseThrow(() -> ApiException.invalid("Выбранное дело не найдено"));
            if (caseIds.contains(caseId)) {
                grant(caseId, userId, admin.id());
            } else {
                membership.deleteById(new CaseMember.Key(caseId, userId));
            }
        }
    }
}
