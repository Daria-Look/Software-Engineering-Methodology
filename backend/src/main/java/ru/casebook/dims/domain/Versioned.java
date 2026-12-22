package ru.casebook.dims.domain;

import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import ru.casebook.dims.api.ApiException;

@MappedSuperclass
public abstract class Versioned extends EntityId {
    @Version
    private long version;

    public long version() {
        return version;
    }

    public void checkVersion(Long expected) {
        if (expected == null || version != expected) {
            throw ApiException.stale();
        }
    }
}
