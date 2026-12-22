package ru.casebook.dims.materials;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.MaterialChanged;

import java.util.Map;

import static ru.casebook.dims.auth.Role.*;

@Service
@Transactional
public class MaterialService {
    private final CaseAccess access;
    private final PersonRepository people;
    private final CasePersonRepository links;
    private final SceneRepository scenes;
    private final InterviewRepository interviews;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final EntityManager em;

    MaterialService(CaseAccess access, PersonRepository people, CasePersonRepository links, SceneRepository scenes,
                    InterviewRepository interviews, AuditService audit, ApplicationEventPublisher events, EntityManager em) {
        this.access = access;
        this.people = people;
        this.links = links;
        this.scenes = scenes;
        this.interviews = interviews;
        this.audit = audit;
        this.events = events;
        this.em = em;
    }

    @Transactional(readOnly = true)
    public Materials load(Actor actor, long caseId) {
        actor.require(DETECTIVE, ASSISTANT, INSPECTOR);
        access.read(actor, caseId);
        return new Materials(people.participants(caseId),
                scenes.findByCaseIdOrderById(caseId).stream().map(IncidentScene::view).toList(),
                interviews.findByCaseIdOrderByInterviewedAtDescIdDesc(caseId).stream().map(Interview::view).toList());
    }

    public long person(Actor actor, long caseId, Long id, Materials.PersonInput input) {
        edit(actor, caseId);
        Person person;
        if (id == null) {
            person = people.save(new Person(input));
            links.save(new CasePerson(caseId, person.id(), input.roleInCase().strip()));
        } else {
            var link = participant(caseId, id);
            person = people.findById(id).orElseThrow();
            person.checkVersion(input.version());
            person.update(input);
            link.changeRole(input.roleInCase());
            // Роль хранится в case_persons, но входит в ту же форму с версией персоны.
            em.lock(person, LockModeType.OPTIMISTIC_FORCE_INCREMENT);
        }
        return changed(actor, caseId, "PERSON", person.id(), id == null);
    }

    public long scene(Actor actor, long caseId, Long id, Materials.SceneInput input) {
        edit(actor, caseId);
        IncidentScene scene;
        if (id == null) {
            scene = scenes.save(new IncidentScene(caseId, input));
        } else {
            scene = scenes.findByCaseIdAndId(caseId, id).orElseThrow(() -> ApiException.missing("Место не найдено"));
            scene.checkVersion(input.version());
            scene.update(input);
        }
        return changed(actor, caseId, "SCENE", scene.id(), id == null);
    }

    public long interview(Actor actor, long caseId, Long id, Materials.InterviewInput input) {
        edit(actor, caseId);
        participant(caseId, input.personId());
        Interview interview;
        if (id == null) {
            interview = interviews.save(new Interview(caseId, actor.id(), input));
        } else {
            interview = interviews.findByCaseIdAndId(caseId, id).orElseThrow(() -> ApiException.missing("Опрос не найден"));
            interview.checkVersion(input.version());
            interview.update(input);
        }
        return changed(actor, caseId, "INTERVIEW", interview.id(), id == null);
    }

    private CasePerson participant(long caseId, long personId) {
        return links.findById(new CasePerson.Key(caseId, personId))
                .orElseThrow(() -> ApiException.missing("В этом деле нет такой персоны"));
    }

    private void edit(Actor actor, long caseId) {
        actor.require(DETECTIVE, ASSISTANT);
        access.edit(actor, caseId);
    }

    private long changed(Actor actor, long caseId, String type, long id, boolean created) {
        audit.record(actor.id(), type + (created ? "_CREATED" : "_UPDATED"), type, id, Map.of("caseId", caseId));
        events.publishEvent(new MaterialChanged(caseId));
        return id;
    }
}
