package ru.casebook.dims.files;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import ru.casebook.dims.api.ApiException;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.ZipFile;

@Service
class FileStorageService {
    private static final long MAX_SIZE = 50L * 1024 * 1024;
    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);
    private final Path root;

    FileStorageService(@Value("${dims.storage-path}") Path root) {
        this.root = root.toAbsolutePath().normalize();
    }

    record Stored(String relativePath, long size, String sha256) {}
    record Upload(String name, String type, Stored stored) {}

    Upload upload(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank() || name.length() > 255 || name.contains("/") || name.contains("\\")
                || name.codePoints().anyMatch(Character::isISOControl)) {
            throw ApiException.invalid("Проверьте имя файла");
        }
        validateSize(file.getSize());
        try (var input = file.getInputStream()) {
            var stored = write("uploads", input);
            return new Upload(name, type(name, resolve(stored.relativePath())), stored);
        } catch (IOException error) {
            throw storageError(error);
        }
    }

    Stored report(byte[] contents) {
        validateSize(contents.length);
        try {
            return write("reports", new ByteArrayInputStream(contents));
        } catch (IOException error) {
            throw storageError(error);
        }
    }

    Path verified(Attachment attachment) {
        var path = resolve(attachment.storagePath());
        try (var in = new DigestInputStream(Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS), digest())) {
            long size = in.transferTo(OutputStream.nullOutputStream());
            var info = attachment.info();
            if (size != info.size() || !hex(in).equals(info.sha256())) {
                throw ApiException.conflict("Контрольная сумма файла не совпадает. Обратитесь к администратору.");
            }
            return path;
        } catch (IOException error) {
            throw storageError(error);
        }
    }

    private Stored write(String directory, InputStream input) throws IOException {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("File writes require a transaction");
        }
        String relative = directory + "/" + UUID.randomUUID();
        var target = resolve(relative);
        Files.createDirectories(target.getParent());
        try (var out = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW);
             var in = new DigestInputStream(input, digest())) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_ROLLED_BACK) return;
                    try {
                        Files.deleteIfExists(target);
                    } catch (IOException e) {
                        log.error("Cannot remove rolled back file {}", relative, e);
                    }
                }
            });
            var buffer = new byte[65536];
            long size = 0;
            int count;
            while ((count = in.read(buffer)) != -1) {
                size += count;
                validateSize(size);
                out.write(buffer, 0, count);
            }
            validateSize(size);
            return new Stored(relative, size, hex(in));
        }
    }

    private Path resolve(String relative) {
        var path = root.resolve(relative).normalize();
        if (!path.startsWith(root) || Files.isSymbolicLink(path.getParent()) || Files.isSymbolicLink(path)) {
            throw ApiException.invalid("Недопустимый путь к файлу");
        }
        return path;
    }

    private void validateSize(long size) {
        if (size <= 0) throw ApiException.invalid("Файл пуст");
        if (size > MAX_SIZE) throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_SIZE", "Файл превышает 50 МБ");
    }

    private String type(String name, Path file) throws IOException {
        var extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        byte[] head;
        try (var stream = Files.newInputStream(file)) {
            head = stream.readNBytes(16);
        }
        var signature = HexFormat.of().formatHex(head);
        var ascii = new String(head, StandardCharsets.US_ASCII);
        switch (extension) {
            case "jpg", "jpeg" -> { if (signature.startsWith("ffd8ff")) return "image/jpeg"; }
            case "png" -> { if (signature.startsWith("89504e470d0a1a0a0000000d49484452")) return "image/png"; }
            case "webp" -> { if (ascii.startsWith("RIFF") && ascii.startsWith("WEBP", 8)) return "image/webp"; }
            case "pdf" -> { if (ascii.startsWith("%PDF-")) return "application/pdf"; }
            case "docx" -> {
                if (signature.startsWith("504b0304") && isDocument(file)) {
                    return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
                }
            }
            case "txt" -> { if (isText(file)) return "text/plain"; }
        }
        throw ApiException.invalid("Проверьте содержимое файла. Допустимы JPG, PNG, WebP, PDF, DOCX и TXT в UTF-8.");
    }

    private boolean isText(Path file) throws IOException {
        try (var reader = Files.newBufferedReader(file)) {
            var buffer = new char[8192];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                for (int i = 0; i < read; i++) if (buffer[i] == 0) return false;
            }
            return true;
        } catch (java.nio.charset.CharacterCodingException ignored) {
            return false;
        }
    }

    private boolean isDocument(Path file) throws IOException {
        try (var zip = new ZipFile(file.toFile())) {
            return zip.getEntry("[Content_Types].xml") != null && zip.getEntry("word/document.xml") != null
                    && zip.getEntry("word/vbaProject.bin") == null;
        } catch (java.util.zip.ZipException ignored) {
            return false;
        }
    }

    private MessageDigest digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String hex(DigestInputStream in) {
        return HexFormat.of().formatHex(in.getMessageDigest().digest());
    }

    private ApiException storageError(IOException cause) {
        log.error("File storage unavailable", cause);
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "STORAGE", "Файловое хранилище недоступно. Повторите попытку позже.");
    }
}
