package ru.casebook.dims.materials;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface InterviewRepository extends JpaRepository<Interview, Long> {
    List<Interview> findByCaseIdOrderByInterviewedAtDescIdDesc(long caseId);
    Optional<Interview> findByCaseIdAndId(long caseId, long id);
}
