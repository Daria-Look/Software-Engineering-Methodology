package ru.casebook.dims.lab;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LabResultRepository extends JpaRepository<LabResult, Long> {
    List<LabResult> findByLabRequestIdIn(Collection<Long> ids);
    Optional<LabResult> findByLabRequestId(long id);
}
