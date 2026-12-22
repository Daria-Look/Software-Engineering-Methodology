package ru.casebook.dims.auth;

import ru.casebook.dims.api.ApiException;

import java.util.UUID;

public record Actor(long id, Role role, UUID sessionId) {
    public void require(Role... roles) {
        for (Role allowed : roles) {
            if (role == allowed) return;
        }
        throw ApiException.forbidden();
    }

    public boolean managesCases() {
        return role == Role.DETECTIVE || role == Role.INSPECTOR;
    }
}
