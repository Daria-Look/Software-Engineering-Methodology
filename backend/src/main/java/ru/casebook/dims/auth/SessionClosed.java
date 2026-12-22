package ru.casebook.dims.auth;

import java.util.UUID;

public record SessionClosed(long userId, UUID sessionId) {}
