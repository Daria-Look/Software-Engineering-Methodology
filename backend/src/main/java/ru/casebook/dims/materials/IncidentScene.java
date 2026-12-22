package ru.casebook.dims.materials;

import jakarta.persistence.*;
import ru.casebook.dims.domain.Coordinates;
import ru.casebook.dims.domain.Versioned;

import java.time.Instant;

@Entity
@Table(name = "incident_scenes")
class IncidentScene extends Versioned {
    private long caseId;
    private String address;
    @Embedded
    private Coordinates coordinates;
    private Instant observedAt;
    private String description;

    protected IncidentScene() {}

    IncidentScene(long caseId, Materials.SceneInput input) {
        this.caseId = caseId;
        update(input);
    }

    void update(Materials.SceneInput input) {
        address = input.address().strip();
        coordinates = input.coordinates();
        observedAt = input.observedAt();
        description = input.description().strip();
    }

    Materials.Scene view() {
        return new Materials.Scene(id(), address, coordinates, observedAt, description, version());
    }
}
