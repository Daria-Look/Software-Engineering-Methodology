package ru.casebook.dims.materials;

import jakarta.persistence.*;
import ru.casebook.dims.domain.Versioned;

@Entity
@Table(name = "persons")
class Person extends Versioned {
    private String fullName;
    private String alias;
    private String contacts;
    private String description;

    protected Person() {}

    Person(Materials.PersonInput input) {
        update(input);
    }

    void update(Materials.PersonInput input) {
        fullName = input.fullName().strip();
        alias = input.alias();
        contacts = input.contacts();
        description = input.description();
    }
}
