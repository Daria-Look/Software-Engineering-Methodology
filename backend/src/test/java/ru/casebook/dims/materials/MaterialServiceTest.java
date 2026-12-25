package ru.casebook.dims.materials;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.MaterialChanged;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;
import static ru.casebook.dims.auth.Role.*;
import static ru.casebook.dims.materials.Materials.*;

class MaterialServiceTest {
    private final CaseAccess access = mock();
    private final PersonRepository people = mock();
    private final CasePersonRepository links = mock();
    private final SceneRepository scenes = mock();
    private final InterviewRepository interviews = mock();
    private final AuditService audit = mock();
    private final ApplicationEventPublisher events = mock();
    private final EntityManager em = mock();
    private final MaterialService service = new MaterialService(access, people, links, scenes, interviews, audit, events, em);
    private final Actor assistant = actor(1, ASSISTANT);
    private final PersonInput person = new PersonInput("К. Браун", "Свидетель", null, null, null, 0L);
    private final SceneInput scene = new SceneInput("Вокзал", null, NOW, "Платформа", 0L);
    private final InterviewInput statement = new InterviewInput(2L, NOW, "Опоздал на поезд", BigDecimal.ONE, 0L);

    @Test
    void inspectorCanReadMaterialsButAnAgentCannot() {
        var inspector = actor(3, INSPECTOR);
        when(scenes.findByCaseIdOrderById(9)).thenReturn(List.of(persisted(new IncidentScene(9, scene), 4)));
        when(interviews.findByCaseIdOrderByInterviewedAtDescIdDesc(9))
                .thenReturn(List.of(persisted(new Interview(9, 1, statement), 5)));
        var materials = service.load(inspector, 9);
        assertThat(materials.scenes()).extracting(Scene::address).containsExactly("Вокзал");
        assertThat(materials.interviews()).extracting(Statement::transcript).containsExactly(statement.transcript());
        assertThatThrownBy(() -> service.load(actor(4, AGENT), 9)).isInstanceOf(ApiException.class);
        verify(access, only()).read(inspector, 9);
        verify(people, only()).participants(9);
    }

    @Test
    void linksANewPersonAndProtectsRoleChangesWithThePersonVersion() {
        when(people.save(any())).thenAnswer(call -> persisted(call.getArgument(0, Person.class), 2));
        assertThat(service.person(assistant, 9, null, person)).isEqualTo(2);
        verify(links).save(any(CasePerson.class));
        var stored = persisted(new Person(person), 2);
        CasePerson link = mock();
        when(links.findById(new CasePerson.Key(9, 2))).thenReturn(Optional.of(link));
        when(people.findById(2L)).thenReturn(Optional.of(stored));
        service.person(assistant, 9, 2L, person);
        verify(link).changeRole("Свидетель");
        verify(em).lock(stored, LockModeType.OPTIMISTIC_FORCE_INCREMENT);
        verify(events, times(2)).publishEvent(new MaterialChanged(9));
    }

    @Test
    void cannotEditAPersonOutsideTheCase() {
        assertThatThrownBy(() -> service.person(assistant, 8, 2L, person)).isInstanceOf(ApiException.class);
        verifyNoInteractions(people, audit, events, em);
    }

    @Test
    void recordsTheSceneInThisCaseOnly() {
        when(scenes.save(any())).thenAnswer(call -> persisted(call.getArgument(0, IncidentScene.class), 3));
        assertThat(service.scene(assistant, 9, null, scene)).isEqualTo(3);
        assertThatThrownBy(() -> service.scene(assistant, 8, 3L, scene)).isInstanceOf(ApiException.class);
        verify(scenes).save(any());
        verify(events, only()).publishEvent(new MaterialChanged(9));
    }

    @Test
    void interviewRequiresAParticipantOfThisCase() {
        when(links.findById(new CasePerson.Key(9, 2))).thenReturn(Optional.of(new CasePerson(9, 2, "Свидетель")));
        when(interviews.save(any())).thenAnswer(call -> persisted(call.getArgument(0, Interview.class), 4));
        assertThat(service.interview(assistant, 9, null, statement)).isEqualTo(4);
        assertThatThrownBy(() -> service.interview(assistant, 8, null, statement)).isInstanceOf(ApiException.class);
        verify(interviews, only()).save(any());
        verify(events, only()).publishEvent(new MaterialChanged(9));
    }
}
