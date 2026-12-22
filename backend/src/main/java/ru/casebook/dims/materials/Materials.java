package ru.casebook.dims.materials;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ru.casebook.dims.domain.Coordinates;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record Materials(List<Participant> people, List<Scene> scenes, List<Statement> interviews) {
    public record Participant(long id, String fullName, String roleInCase, String alias, String contacts,
                              String description, long version) {}
    public record Scene(long id, String address, Coordinates coordinates, Instant observedAt, String description,
                        long version) {}
    public record Statement(long id, long personId, long interviewerId, Instant interviewedAt, String transcript,
                            BigDecimal credibility, long version) {}

    record PersonInput(@NotBlank @Size(max = 250) String fullName, @NotBlank @Size(max = 40) String roleInCase,
                       @Size(max = 120) String alias, @Size(max = 2000) String contacts,
                       @Size(max = 10000) String description, Long version) {}
    record SceneInput(@NotBlank @Size(max = 2000) String address, @Valid Coordinates coordinates,
                      @PastOrPresent Instant observedAt, @NotBlank @Size(max = 20000) String description, Long version) {}
    record InterviewInput(@NotNull @Positive Long personId, @NotNull @PastOrPresent Instant interviewedAt,
                          @NotBlank @Size(max = 100000) String transcript,
                          @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 4) BigDecimal credibility,
                          Long version) {}
}
