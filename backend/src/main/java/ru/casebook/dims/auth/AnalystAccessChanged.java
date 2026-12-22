package ru.casebook.dims.auth;

import java.util.Set;

public record AnalystAccessChanged(long adminId, long analystId, Set<Long> retainedCases) {}
