package edu.myhug.domain;

import jakarta.persistence.*;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "MessageAttachments")
@Getter
@Setter
@NoArgsConstructor
public class MessageAttachment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "AttachmentId")
    private Long attachmentId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "MessageId", nullable = false)
    private Message message;

    @Column(name = "FileName", nullable = false, length = 180)
    private String fileName;

    @Column(name = "ContentType", nullable = false, length = 100)
    private String contentType;

    @Column(name = "SizeBytes", nullable = false)
    private long sizeBytes;

    @Column(name = "Content", nullable = false, columnDefinition = "varbinary(max)")
    private byte[] content;

    @Column(name = "UploadedAt", nullable = false)
    private LocalDateTime uploadedAt;
}
