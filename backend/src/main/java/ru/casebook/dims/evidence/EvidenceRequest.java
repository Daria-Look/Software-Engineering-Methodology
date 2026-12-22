package ru.casebook.dims.evidence;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ru.casebook.dims.domain.Coordinates;
import ru.casebook.dims.domain.Priority;

import java.time.Instant;

record EvidenceRequest(@NotBlank @Size(max = 250) String title,
                       @NotNull Evidence.Type type,
                       @NotBlank @Size(max = 30000) String description,
                       @NotNull Priority importance,
                       @NotNull @PastOrPresent Instant foundAt,
                       @NotBlank @Size(max = 2000) String location,
                       @Valid Coordinates coordinates,
                       @Pattern(regexp = "[a-zA-Z0-9_-]{1,64}") String clientRequestId,
                       @PositiveOrZero Long version) {}
