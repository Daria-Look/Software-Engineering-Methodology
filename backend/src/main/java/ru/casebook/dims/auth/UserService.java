package ru.casebook.dims.auth;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.api.PageResult;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.CaseRepository;
import ru.casebook.dims.notification.NotificationService;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static ru.casebook.dims.auth.UserController.*;

@Service
@Transactional(readOnly = true)
class UserService {
    private final UserRepository users;
    private final RoleRepository roles;
    private final CaseRepository cases;
    private final CaseAccess access;
    private final AuthService auth;
    private final AuditService audit;
    private final NotificationService notices;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    UserService(UserRepository users, RoleRepository roles, CaseRepository cases, CaseAccess access, AuthService auth,
                AuditService audit, NotificationService notices, ApplicationEventPublisher events, Clock clock) {
        this.users = users;
        this.roles = roles;
        this.cases = cases;
        this.access = access;
        this.auth = auth;
        this.audit = audit;
        this.notices = notices;
        this.events = events;
        this.clock = clock;
    }

    PageResult<Row> search(String q, Role role, UserAccount.Status status, int page, int size) {
        return PageResult.from(users.search(q.strip(), role, status, PageResult.request(page, size)).map(Row::of));
    }

    List<Option> directory() {
        return cases.directory().stream().map(c -> new Option(c.id(), c.title(), c.number())).toList();
    }

    Details details(long id) {
        var user = users.findById(id).orElseThrow(() -> ApiException.missing("Пользователь не найден"));
        return new Details(Row.of(user), user.jobTitle(), user.officeAddress(), access.grants(id));
    }

    @Transactional
    public Details create(Actor admin, Create input) {
        admin.require(Role.ADMIN);
        validate(input.role(), input.caseIds());
        var user = auth.create(input.login(), input.fullName(), input.role(), input.password(), admin.id());
        access.replaceGrants(admin, user.id(), input.caseIds());
        if (!input.caseIds().isEmpty()) changed(admin, user, input.caseIds());
        return details(user.id());
    }

    @Transactional
    public Details assign(Actor admin, long id, Access input) {
        var target = editable(admin, id, input.version());
        validate(input.role(), input.caseIds());
        boolean roleChanged = target.role() != input.role();
        if (!roleChanged && access.grants(id).equals(input.caseIds())) return details(id);
        boolean wasAnalyst = target.role() == Role.LAB_ANALYST;
        access.replaceGrants(admin, id, input.caseIds());
        target.assign(roles.findByName(input.role()), clock.instant());
        if (roleChanged) auth.revoke(id);
        changed(admin, target, input.caseIds());
        users.flush();
        if (wasAnalyst) {
            events.publishEvent(new AnalystAccessChanged(admin.id(), id, roleChanged ? Set.of() : input.caseIds()));
        }
        return details(id);
    }

    @Transactional
    public void block(Actor admin, long id, long version) {
        var target = editable(admin, id, version);
        target.block();
        auth.revoke(id);
        audit.record(admin.id(), "USER_BLOCKED", "USER", id);
        if (target.role() == Role.LAB_ANALYST) {
            events.publishEvent(new AnalystAccessChanged(admin.id(), id, Set.of()));
        }
    }

    private UserAccount editable(Actor admin, long id, long version) {
        admin.require(Role.ADMIN);
        if (admin.id() == id) throw ApiException.conflict("Нельзя изменить собственные полномочия");
        var user = users.lock(id).orElseThrow(() -> ApiException.missing("Пользователь не найден"));
        if (!user.active()) throw ApiException.conflict("Учётная запись заблокирована");
        user.checkVersion(version);
        return user;
    }

    private void changed(Actor admin, UserAccount user, Set<Long> grants) {
        audit.record(admin.id(), "ACCESS_CHANGED", "USER", user.id(), Map.of("role", user.role(), "caseIds", grants));
        notices.send(user.id(), "ACCESS_CHANGED", "USER", user.id(), null, "Администратор обновил ваши права доступа");
    }

    private void validate(Role role, Set<Long> caseIds) {
        if (role == Role.ADMIN && !caseIds.isEmpty()) {
            throw ApiException.invalid("Администратору не назначаются дела");
        }
    }
}
