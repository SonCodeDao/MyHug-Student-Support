package edu.myhug.repository;

import edu.myhug.domain.MessageAttachment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface MessageAttachmentRepository extends JpaRepository<MessageAttachment, Long> {
    @Query(
            "select a.attachmentId as attachmentId, a.fileName as fileName, a.contentType as"
                + " contentType, a.sizeBytes as sizeBytes, a.message.messageId as messageId from"
                + " MessageAttachment a where a.message.messageId in :messageIds order by"
                + " a.attachmentId")
    List<AttachmentSummary> findSummariesByMessageIds(
            @Param("messageIds") Collection<Long> messageIds);

    List<MessageAttachment> findByMessage_MessageIdOrderByAttachmentIdAsc(Long messageId);

    interface AttachmentSummary {
        Long getAttachmentId();

        String getFileName();

        String getContentType();

        Long getSizeBytes();

        Long getMessageId();
    }
}
