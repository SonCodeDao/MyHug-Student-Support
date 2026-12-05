package edu.myhug.domain;

import jakarta.persistence.*;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "ApplicationAttachments")
@Getter
@Setter
public class ApplicationAttachment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "AttachmentId")
    private Long attachmentId;

    @Column(name = "ApplicationId")
    private Long applicationId;

    @Column(name = "Filename", length = 180)
    private String filename;

    @Column(name = "ContentType", length = 80)
    private String contentType;

    @Column(name = "Content", columnDefinition = "varbinary(max)")
    private byte[] content;

    @Column(name = "UploadedAt")
    private LocalDateTime uploadedAt;

    @Column(name = "AttachmentType", nullable = false, length = 20)
    private String attachmentType = "STUDENT";
}
