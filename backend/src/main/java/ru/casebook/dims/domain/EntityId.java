package ru.casebook.dims.domain;

import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.SequenceGenerator;

@MappedSuperclass
public abstract class EntityId {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "dims")
    @SequenceGenerator(name = "dims", sequenceName = "dims_id", initialValue = 1000, allocationSize = 1)
    private Long id;

    public Long id() {
        return id;
    }
}
