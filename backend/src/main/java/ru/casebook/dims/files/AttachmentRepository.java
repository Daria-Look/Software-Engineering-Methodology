package ru.casebook.dims.files;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

interface AttachmentRepository extends JpaRepository<Attachment, Long> {
    List<Attachment> findByEvidenceIdInOrderById(Collection<Long> ids);
    List<Attachment> findByTaskIdInOrderById(Collection<Long> ids);
    List<Attachment> findByLabResultIdInOrderById(Collection<Long> ids);
    List<Attachment> findByReportIdInOrderById(Collection<Long> ids);
}
