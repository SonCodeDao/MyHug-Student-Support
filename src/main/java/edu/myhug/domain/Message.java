package edu.myhug.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "Messages")
@Getter
@Setter
@NoArgsConstructor
public class Message {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "MessageId")
  private Long messageId;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "ConversationId", nullable = false)
  private Conversation conversation;

  @Column(name = "SenderRole", nullable = false, length = 16)
  private String senderRole;

  @Lob
  @Column(name = "Body", nullable = false, columnDefinition = "nvarchar(max)")
  private String body;

  public String getStudentVisibleBody() {
    if (body != null && "SYSTEM".equals(senderRole) && body.contains(" đã phân công ")) {
      int reason = body.indexOf(". Lý do: ");
      if (reason >= 0) return body.substring(0, reason + 1);
    }
    return body;
  }

  @Column(name = "Provider", length = 24)
  private String provider;

  @Column(name = "SourceArticleIds", length = 500)
  private String sourceArticleIds;

  @Lob
  @Column(name = "SourceLinks", columnDefinition = "nvarchar(max)")
  private String sourceLinks;

  @Column(name = "CreatedAt", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "ReadAt")
  private LocalDateTime readAt;
}
