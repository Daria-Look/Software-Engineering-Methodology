package ru.casebook.dims.materials;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

interface PersonRepository extends JpaRepository<Person, Long> {
    @Query("""
            select new ru.casebook.dims.materials.Materials$Participant(
                p.id, p.fullName, cp.roleInCase, p.alias, p.contacts, p.description, p.version)
            from CasePerson cp join Person p on p.id = cp.id.personId where cp.id.caseId = :caseId
            order by p.fullName, p.id
            """)
    List<Materials.Participant> participants(long caseId);
}
