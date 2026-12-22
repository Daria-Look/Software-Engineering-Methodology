package ru.casebook.dims.report;

import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.auth.Role;
import ru.casebook.dims.cases.CaseFile;
import ru.casebook.dims.domain.Priority;
import ru.casebook.dims.materials.MaterialService;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;

@ExtendWith(MockitoExtension.class)
class ReportBuilderTest {
    @Mock MaterialService materials;
    @InjectMocks ReportBuilder builder;

    @ParameterizedTest
    @ValueSource(strings = {"title", "description", "openedAt", "priority", "status", "responsibleUserId"})
    void rejectsAnIncompleteCaseBeforeCollectingMaterials(String missing) {
        var file = new CaseFile() {};
        ReflectionTestUtils.setField(file, "title", "Пропажа ключа");
        ReflectionTestUtils.setField(file, "description", "Замок цел");
        ReflectionTestUtils.setField(file, "openedAt", NOW);
        ReflectionTestUtils.setField(file, "priority", Priority.HIGH);
        ReflectionTestUtils.setField(file, "responsibleUserId", 1L);
        Object value = switch (missing) {
            case "title", "description" -> "  ";
            case "responsibleUserId" -> 0L;
            default -> null;
        };
        ReflectionTestUtils.setField(file, missing, value);
        var options = new ReportController.Options(ReportController.Format.TXT, ReportController.Template.SECTIONS);

        assertThatThrownBy(() -> builder.build(actor(1, Role.DETECTIVE), file, options))
                .isInstanceOf(ApiException.class).hasMessageContaining("обязательные поля дела");
        verifyNoInteractions(materials);
    }
}
