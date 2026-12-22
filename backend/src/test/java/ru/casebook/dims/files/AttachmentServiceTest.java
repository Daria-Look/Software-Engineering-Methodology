package ru.casebook.dims.files;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import ru.casebook.dims.api.ApiException;

import java.nio.file.Path;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;
import static ru.casebook.dims.files.AttachmentService.Owner.*;

class AttachmentServiceTest {
    private final AttachmentRepository files = mock();
    private final FileStorageService storage = mock();
    private final AttachmentService service = new AttachmentService(files, storage, CLOCK);
    private final FileStorageService.Stored stored = new FileStorageService.Stored("uploads/1", 3, "abc");
    private final MultipartFile input = new MockMultipartFile("files", "note.txt", "text/plain", new byte[3]);

    @Test
    void savesFilesOnTheSpecifiedOwnerWithTheUploadTimeAndAuthor() {
        when(storage.upload(input)).thenReturn(new FileStorageService.Upload("note.txt", "text/plain", stored));
        when(files.save(any())).thenAnswer(call -> persisted(call.getArgument(0, Attachment.class), 8));
        var result = service.save(TASK, 1, 2, List.of(input));
        assertThat(result).containsExactly(new AttachmentService.FileInfo(8, "note.txt", "text/plain", 3, "abc", 2, NOW));
        verify(files).save(argThat(row -> Objects.equals(row.taskId(), 1L) && row.evidenceId() == null));
    }

    @Test
    void rejectsSixFilesAndExternalUploadsToTheReportsFolder() {
        assertThat(service.save(EVIDENCE, 1, 2, List.of())).isEmpty();
        assertThatThrownBy(() -> service.save(EVIDENCE, 1, 2, Collections.nCopies(6, input)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.save(REPORT, 1, 2, List.of(input))).isInstanceOf(ApiException.class);
        verifyNoInteractions(files, storage);
    }

    @Test
    void recordsOnlySuccessfullyStoredReports() {
        var bytes = new byte[3];
        when(storage.report(bytes)).thenReturn(new FileStorageService.Stored("reports/1", 3, "abc"));
        when(files.save(any())).thenAnswer(call -> persisted(call.getArgument(0, Attachment.class), 5));
        assertThat(service.report(9, 2, "report.txt", "text/plain", bytes).id()).isEqualTo(5);
        var empty = new byte[0];
        when(storage.report(empty)).thenThrow(ApiException.invalid("Файл пуст"));
        assertThatThrownBy(() -> service.report(9, 2, "empty.txt", "text/plain", empty)).hasMessage("Файл пуст");
        verify(files).save(argThat(row -> Objects.equals(row.reportId(), 9L)));
    }

    @Test
    void groupsByOwnerAndVerifiesContentBeforeSendingIt() {
        assertThat(service.list(LAB_RESULT, List.of())).isEmpty();
        verifyNoInteractions(files);
        var row = persisted(new Attachment(LAB_RESULT, 9, "note.txt", "text/plain", stored, 2, NOW), 3);
        when(files.findByLabResultIdInOrderById(List.of(9L))).thenReturn(List.of(row));
        assertThat(service.list(LAB_RESULT, List.of(9L))).containsEntry(9L, List.of(row.info()));

        when(files.findById(3L)).thenReturn(Optional.of(row));
        assertThatThrownBy(() -> service.download(TASK, 9, 3)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.download(LAB_RESULT, 10, 3)).isInstanceOf(ApiException.class);
        verifyNoInteractions(storage);
        when(storage.verified(row)).thenReturn(Path.of("note.txt"));
        var result = service.download(LAB_RESULT, 9, 3);
        verify(storage).verified(row);
        assertThat(result.getHeaders().getContentDisposition().getFilename()).isEqualTo("note.txt");
        assertThat(result.getHeaders().getContentLength()).isEqualTo(3);
        assertThat(result.getHeaders().getCacheControl()).contains("no-store");
    }
}
