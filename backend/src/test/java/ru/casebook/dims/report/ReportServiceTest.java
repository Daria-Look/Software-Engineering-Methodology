package ru.casebook.dims.report;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.UserAccount;
import ru.casebook.dims.auth.UserRepository;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.CaseFile;
import ru.casebook.dims.files.AttachmentService;
import ru.casebook.dims.files.AttachmentService.FileInfo;
import ru.casebook.dims.notification.NotificationService;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;
import static ru.casebook.dims.auth.Role.*;
import static ru.casebook.dims.files.AttachmentService.Owner.REPORT;
import static ru.casebook.dims.report.Report.Status.APPROVED;
import static ru.casebook.dims.report.ReportController.*;

class ReportServiceTest {
    private final ReportRepository reports = mock();
    private final ReportBuilder builder = mock();
    private final CaseAccess access = mock();
    private final UserRepository users = mock();
    private final AttachmentService attachments = mock();
    private final AuditService audit = mock();
    private final NotificationService notices = mock();
    private final ReportService service = new ReportService(reports, builder, access, users, attachments, audit, notices, CLOCK);
    private final Actor detective = actor(1, DETECTIVE);
    private final Actor inspector = actor(2, INSPECTOR);
    private final UserAccount author = employee(1, DETECTIVE);
    private final CaseFile file = mock();
    private final Options options = new Options(Format.HTML, Template.SECTIONS);
    private final ReportDocument document = ReportDocument.create("Итоги", options,
            List.of(new ReportDocument.Section("Улики", List.of("Записка <в конверте>"))), List.of("Э-2"), true);
    private final FileInfo attachment = new FileInfo(3, "О-8.html", "text/html", 500L, "a".repeat(64), 1, NOW);
    private final Report report = persisted(new Report(9, 1, "Итоги", NOW, true), 8);

    @BeforeEach
    void prepare() {
        report.register();
        report.approve(attachment.sha256());
        when(access.read(detective, 9)).thenReturn(file);
        when(access.lock(detective, 9)).thenReturn(file);
        when(access.read(inspector, 9)).thenReturn(file);
        when(access.user(1)).thenReturn(author);
        when(builder.build(detective, file, options)).thenReturn(document);
    }

    @Test
    void inspectorCannotSeeOrDownloadATheoryBeforeTheCaseIsClosed() {
        when(reports.findByCaseIdAndStatusOrderByIdDesc(9, APPROVED)).thenReturn(List.of(report));
        when(reports.findByCaseIdAndIdAndStatus(9, 8, APPROVED)).thenReturn(Optional.of(report));
        when(attachments.list(REPORT, List.of(8L))).thenReturn(Map.of(8L, List.of(attachment)));
        when(users.findAllById(List.of(1L))).thenReturn(List.of(author));
        assertThat(service.list(inspector, 9)).isEmpty();
        assertThatThrownBy(() -> service.download(inspector, 9, 8)).isInstanceOf(ApiException.class);
        when(file.closed()).thenReturn(true);
        assertThat(service.list(inspector, 9)).extracting(Item::author).containsExactly(author.fullName());
        verify(attachments, never()).download(any(), anyLong(), anyLong());
    }

    @Test
    void previewRequiresClearanceAndDoesNotSave() {
        assertThat(service.preview(detective, 9, options)).isEqualTo(document);
        assertThatThrownBy(() -> service.preview(actor(3, ASSISTANT), 9, options)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.list(actor(3, ASSISTANT), 9)).isInstanceOf(ApiException.class);
        verify(builder, only()).build(detective, file, options);
        verifyNoInteractions(reports, attachments, audit);
    }

    @Test
    void requiresAnUnchangedPreviewAndConfirmationOfOutstandingExaminations() {
        var changed = new Approval(options, "Предыдущая версия", true);
        var pending = new Approval(options, document.fingerprint(), false);
        assertThatThrownBy(() -> service.approve(detective, 9, changed)).hasMessageContaining("изменились");
        assertThatThrownBy(() -> service.approve(detective, 9, pending)).hasMessageContaining("экспертизы");
        verifyNoInteractions(reports, attachments, notices, audit);
    }

    @Test
    void approvesThePreviewWithEscapedContentAndNotifiesOnlyAuthorizedReaders() {
        var reader = employee(2, INSPECTOR);
        when(access.active(9, DETECTIVE, INSPECTOR)).thenReturn(List.of(author, reader));
        when(reports.save(any())).thenAnswer(call -> {
            var saved = persisted(call.getArgument(0, Report.class), 8);
            saved.register();
            return saved;
        });
        when(attachments.report(eq(8L), eq(1L), eq("О-8.html"), startsWith("text/html"), any())).thenReturn(attachment);
        var saved = service.approve(detective, 9, new Approval(options, document.fingerprint(), true));
        assertThat(saved.file()).isEqualTo(attachment);
        verify(reports).save(argThat(r -> attachment.sha256().equals(r.fileHash())));
        verify(attachments).report(eq(8L), eq(1L), eq("О-8.html"), startsWith("text/html"),
                argThat(bytes -> new String(bytes, StandardCharsets.UTF_8).contains("Записка &lt;в конверте&gt;")));
        verify(notices, only()).send(eq(1L), eq("REPORT_APPROVED"), eq("REPORT"), eq(8L), eq(9L), contains("О-8"));
    }

    @Test
    void missingOrMismatchedFilesNeverReachTheReader() {
        when(reports.findByCaseIdAndStatusOrderByIdDesc(9, APPROVED)).thenReturn(List.of(report));
        when(reports.findByCaseIdAndIdAndStatus(9, 8, APPROVED)).thenReturn(Optional.of(report));
        assertThatThrownBy(() -> service.list(detective, 9)).isInstanceOf(ApiException.class);
        var other = new FileInfo(3, "О-8.html", "text/html", 300L, "b".repeat(64), 1, NOW);
        when(attachments.list(REPORT, List.of(8L))).thenReturn(Map.of(8L, List.of(other)));
        assertThatThrownBy(() -> service.download(detective, 9, 8)).hasMessageContaining("целостность");
        verify(attachments, never()).download(any(), anyLong(), anyLong());
    }

    @Test
    void downloadsOnlyTheVerifiedAttachment() {
        ResponseEntity<Resource> data = ResponseEntity.ok(new ByteArrayResource(new byte[]{1}));
        when(reports.findByCaseIdAndIdAndStatus(9, 8, APPROVED)).thenReturn(Optional.of(report));
        when(attachments.list(REPORT, List.of(8L))).thenReturn(Map.of(8L, List.of(attachment)));
        when(attachments.download(REPORT, 8, 3)).thenReturn(data);
        assertThat(service.download(detective, 9, 8)).isSameAs(data);
        verify(attachments).download(REPORT, 8, 3);
    }
}
