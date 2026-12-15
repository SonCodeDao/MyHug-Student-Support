package edu.myhug.repository;

import edu.myhug.domain.ApplicationAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationAttachmentRepository
    extends JpaRepository<ApplicationAttachment, Long> {
  java.util.List<ApplicationAttachment> findByApplicationIdOrderByUploadedAtAsc(Long applicationId);

  java.util.List<ApplicationAttachment> findByApplicationIdAndAttachmentTypeOrderByUploadedAtAsc(
      Long applicationId, String attachmentType);

  boolean existsByApplicationIdAndAttachmentTypeAndContentTypeIn(
      Long applicationId, String attachmentType, java.util.Collection<String> contentTypes);

  long countByApplicationIdAndAttachmentType(Long applicationId, String attachmentType);
}
