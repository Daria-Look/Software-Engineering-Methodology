package ru.casebook.dims.report;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface ReportRepository extends JpaRepository<Report, Long> {
    List<Report> findByCaseIdAndStatusOrderByIdDesc(long caseId, Report.Status status);
    Optional<Report> findByCaseIdAndIdAndStatus(long caseId, long id, Report.Status status);
}
