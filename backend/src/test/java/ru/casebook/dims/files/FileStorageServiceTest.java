package ru.casebook.dims.files;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import ru.casebook.dims.api.ApiException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HexFormat;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;

class FileStorageServiceTest {
    @TempDir Path directory;
    private FileStorageService storage;

    @BeforeEach
    void start() {
        storage = new FileStorageService(directory);
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
    }

    @AfterEach
    void finish() {
        TransactionSynchronizationManager.clear();
    }

    @Test
    void requiresAnActiveTransactionForWrites() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
        assertThatIllegalStateException().isThrownBy(() -> storage.report(new byte[]{1}));
        assertThat(directory).isEmptyDirectory();
    }

    @ParameterizedTest
    @CsvSource({
            "photo.jpeg, ffd8ff, image/jpeg",
            "photo.JPG, ffd8ff, image/jpeg",
            "photo.png, 89504e470d0a1a0a0000000d49484452, image/png",
            "photo.webp, 524946460000000057454250, image/webp",
            "note.pdf, 255044462d312e37, application/pdf"
    })
    void selectsMediaTypeFromFileSignature(String name, String signature, String type) {
        var file = new MockMultipartFile("files", name, "application/octet-stream", HexFormat.of().parseHex(signature));
        assertThat(storage.upload(file).type()).isEqualTo(type);
    }

    @ParameterizedTest
    @CsvSource({"note.txt, fffe0001", "note.docx, 504b0304", "photo.webp, 52494646"})
    void rejectsUnreadableDocumentsAndIncompleteSignatures(String name, String input) {
        var file = new MockMultipartFile("files", name, null, HexFormat.of().parseHex(input));
        assertThatThrownBy(() -> storage.upload(file)).isInstanceOf(ApiException.class)
                .hasMessageContaining("Проверьте содержимое");
    }

    @Test
    void rejectsAnOversizedFileBeforeOpeningTheStream() throws Exception {
        MultipartFile input = mock();
        when(input.getOriginalFilename()).thenReturn("file.txt");
        when(input.getSize()).thenReturn(52428801L);
        assertThatThrownBy(() -> storage.upload(input)).isInstanceOf(ApiException.class).hasMessageContaining("50 МБ");
        verify(input, never()).getInputStream();
        assertThat(directory).isEmptyDirectory();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "a/b.txt", "a\\b.txt", "file\n.txt"})
    void rejectsAnInvalidFileName(String name) {
        var input = new MockMultipartFile("files", name, "text/plain", new byte[]{65});
        assertThatThrownBy(() -> storage.upload(input)).isInstanceOf(ApiException.class);
        assertThat(directory).isEmptyDirectory();
    }

    @Test
    void checksTheStoredBytesAndCleansUpARolledBackWrite() throws IOException {
        var upload = storage.upload(new MockMultipartFile("files", "record.txt", "text/plain", new byte[]{65, 66}));
        var row = persisted(new Attachment(AttachmentService.Owner.EVIDENCE, 7, upload.name(), upload.type(),
                upload.stored(), 8, NOW), 5);
        var path = storage.verified(row);
        assertThat(path).hasBinaryContent(new byte[]{65, 66});
        Files.write(path, new byte[]{66, 65});
        assertThatThrownBy(() -> storage.verified(row)).hasMessageContaining("Контрольная сумма");
        TransactionSynchronizationManager.getSynchronizations().forEach(
                hook -> hook.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        assertThat(path).doesNotExist();
    }

    @Test
    void committedReportRemainsReadableAndMissingFilesAreReported() throws IOException {
        byte[] contents = "Пропажа".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        var stored = storage.report(contents);
        var attachment = persisted(new Attachment(AttachmentService.Owner.REPORT, 7, "report.txt",
                "text/plain", stored, 8, NOW), 5);
        TransactionSynchronizationManager.getSynchronizations().forEach(
                hook -> hook.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
        var path = storage.verified(attachment);
        assertThat(path).hasBinaryContent(contents);
        Files.delete(path);
        assertThatThrownBy(() -> storage.verified(attachment)).isInstanceOf(ApiException.class)
                .hasMessageContaining("хранилище недоступно");
    }

    @Test
    void rejectsEmptyDocumentsAndBinaryDataInATextFile() {
        assertThatThrownBy(() -> storage.report(new byte[0])).hasMessage("Файл пуст");
        var bad = new MockMultipartFile("files", "record.txt", "text/plain", new byte[]{65, 0});
        assertThatThrownBy(() -> storage.upload(bad)).isInstanceOf(ApiException.class);
    }

    @Test
    void acceptsWordDocumentsOnlyWithContentTypesAndADocumentPart() throws IOException {
        assertThat(storage.upload(document("[Content_Types].xml", "word/document.xml")).type()).contains("wordprocessingml");
        assertThatThrownBy(() -> storage.upload(document("word/document.xml"))).isInstanceOf(ApiException.class);
    }

    private MultipartFile document(String... entries) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            for (var entry : entries) {
                zip.putNextEntry(new ZipEntry(entry));
                zip.write("<test/>".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return new MockMultipartFile("files", "record.docx", null, bytes.toByteArray());
    }
}
