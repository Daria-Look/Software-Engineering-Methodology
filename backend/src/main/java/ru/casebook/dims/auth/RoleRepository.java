package ru.casebook.dims.auth;

import org.springframework.data.repository.Repository;

interface RoleRepository extends Repository<AccountRole, Long> {
    AccountRole findByName(Role name);
}
