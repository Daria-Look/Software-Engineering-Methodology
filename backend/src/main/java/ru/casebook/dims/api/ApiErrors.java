package ru.casebook.dims.api;

import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
class ApiErrors {
    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

    record Error(String code, String message, Map<String, ?> details) {}

    @ExceptionHandler
    ResponseEntity<Error> handle(ApiException error) {
        return ResponseEntity.status(error.status()).body(new Error(error.code(), error.getMessage(), error.details()));
    }

    @ExceptionHandler
    ResponseEntity<Error> validation(MethodArgumentNotValidException error) {
        var fields = new LinkedHashMap<String, String>();
        error.getBindingResult().getFieldErrors().forEach(e -> fields.putIfAbsent(e.getField(), e.getDefaultMessage()));
        return handle(new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION", "Проверьте заполнение полей", fields));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            ConstraintViolationException.class, HandlerMethodValidationException.class})
    ResponseEntity<Error> malformed() {
        return handle(ApiException.invalid("Проверьте формат и допустимые значения полей"));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<Error> tooLarge() {
        return handle(new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_SIZE", "Допустимый размер файла — до 50 МБ"));
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<Error> stale() {
        return handle(ApiException.stale());
    }

    @ExceptionHandler
    ResponseEntity<Error> integrity(DataIntegrityViolationException error) {
        log.warn("Database constraint rejected a change ({})", error.getMostSpecificCause().getClass().getSimpleName());
        return handle(ApiException.conflict("Изменения нарушают целостность данных. Проверьте, нет ли дубликата."));
    }
}
