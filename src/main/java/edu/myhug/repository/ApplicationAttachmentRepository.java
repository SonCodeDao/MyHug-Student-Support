package edu.myhug.repository;

import edu.myhug.domain.ApplicationAttachment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationAttachmentRepository extends JpaRepository<ApplicationAttachment, Long> {
    java.util.List<ApplicationAttachment> findByApplicationIdOrderByUploadedAtAsc(Long applicationId);
    long countByApplicationId(Long applicationId);
}
