package ru.casebook.dims.materials;

import org.springframework.data.jpa.repository.JpaRepository;

interface CasePersonRepository extends JpaRepository<CasePerson, CasePerson.Key> {}
