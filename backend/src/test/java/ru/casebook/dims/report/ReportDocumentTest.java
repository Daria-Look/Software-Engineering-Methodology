package ru.casebook.dims.report;

import org.junit.jupiter.api.Test;
import ru.casebook.dims.api.ApiException;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static ru.casebook.dims.report.ReportController.*;
import static ru.casebook.dims.report.ReportDocument.Section;

class ReportDocumentTest {
    private static final Options OPTIONS = new Options(Format.HTML, Template.SECTIONS);

    @Test
    void includesFourMillionCharactersAcrossMultipleSections() {
        var sections = List.of(new Section("Осмотр", List.of("а".repeat(1_000_000))),
                new Section("Результаты", Collections.nCopies(30, "б".repeat(100_000))));

        var document = ReportDocument.create("Дело", OPTIONS, sections, List.of(), false);

        assertThat(document.sections()).isEqualTo(sections);
        assertThat(document.fingerprint()).hasSize(64);
    }

    @Test
    void rejectsTheFirstExcessCharacterInsteadOfTruncatingTheLastSection() {
        var sections = List.of(new Section("Результаты", Collections.nCopies(40, "а".repeat(100_000))),
                new Section("Осмотр", List.of("б")));

        assertThatThrownBy(() -> ReportDocument.create("Дело", OPTIONS, sections, List.of(), false))
                .isInstanceOf(ApiException.class).hasMessageContaining("объём материалов");
    }
}
