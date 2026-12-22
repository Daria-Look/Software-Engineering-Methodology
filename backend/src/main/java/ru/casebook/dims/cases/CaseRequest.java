package ru.casebook.dims.cases;

import jakarta.validation.constraints.*;
import ru.casebook.dims.domain.Priority;

import java.time.LocalDate;
import java.util.Set;

record CaseRequest(@NotBlank @Size(max = 250) String title,
                   @NotNull @PastOrPresent LocalDate openedAt,
                   @NotNull Priority priority,
                   @NotBlank @Size(max = 20000) String description,
                   @Size(max = 80) String category,
                   @NotNull @Positive Long responsibleUserId,
                   @Size(max = 200) Set<@NotNull @Positive Long> memberIds,
                   @PositiveOrZero Long version) {}
