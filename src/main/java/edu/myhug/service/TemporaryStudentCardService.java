package edu.myhug.service;

import edu.myhug.domain.Account;
import edu.myhug.domain.ApplicationEvent;
import edu.myhug.domain.StudentApplication;
import edu.myhug.repository.ApplicationAttachmentRepository;
import edu.myhug.repository.ApplicationEventRepository;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.imageio.ImageIO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TemporaryStudentCardService {
  private static final List<String> IMAGE_TYPES = List.of("image/png", "image/jpeg");
  private static final Set<String> ACTIVE_STATES =
      Set.of("REVIEWING", "NEEDS_INFO", "APPROVAL_PENDING", "APPROVED");
  private static final DateTimeFormatter CARD_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
  private final ApplicationEventRepository events;
  private final ApplicationAttachmentRepository attachments;

  public Optional<LocalDateTime> expiresAt(StudentApplication item) {
    if (!"cap-lai-the".equals(item.getProcedureId()) || !ACTIVE_STATES.contains(item.getStatus())
        || item.getDeliveredAt() != null) {
      return Optional.empty();
    }
    return events.findFirstByApplicationIdAndActionOrderByEventIdAsc(item.getApplicationId(), "RECEIVED")
        .map(ApplicationEvent::getCreatedAt)
        .map(issued -> issued.plusDays(5))
        .filter(expires -> expires.isAfter(LocalDateTime.now()))
        .filter(expires -> attachments.existsByApplicationIdAndAttachmentTypeAndContentTypeIn(
            item.getApplicationId(), "STUDENT", IMAGE_TYPES));
  }

  public byte[] render(StudentApplication item, Account student, String campus, LocalDateTime expires)
      throws IOException {
    var photo = attachments
        .findFirstByApplicationIdAndAttachmentTypeAndContentTypeInOrderByUploadedAtDescAttachmentIdDesc(
            item.getApplicationId(), "STUDENT", IMAGE_TYPES)
        .orElseThrow(() -> new IOException("Missing portrait"));
    BufferedImage portrait = readPortrait(photo.getContent());
    BufferedImage card = new BufferedImage(1000, 620, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = card.createGraphics();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
      g.setColor(new Color(250, 248, 247));
      g.fillRect(0, 0, 1000, 620);
      g.setColor(new Color(123, 30, 51));
      g.fillRect(0, 0, 1000, 160);
      g.setColor(Color.WHITE);
      write(g, "TRƯỜNG ĐẠI HỌC MYHUG", 48, 59, 28, 900, Font.BOLD);
      write(g, "THẺ SINH VIÊN TẠM", 48, 122, 44, 900, Font.BOLD);

      int cropWidth = Math.min(portrait.getWidth(), portrait.getHeight() * 4 / 5);
      int cropHeight = Math.min(portrait.getHeight(), portrait.getWidth() * 5 / 4);
      int x = (portrait.getWidth() - cropWidth) / 2;
      int y = (portrait.getHeight() - cropHeight) / 2;
      g.drawImage(portrait, 48, 203, 272, 483, x, y, x + cropWidth, y + cropHeight, null);

      g.setColor(new Color(35, 37, 52));
      write(g, student.getFullName(), 316, 255, 38, 630, Font.BOLD);
      write(g, "Mã sinh viên " + student.getStudentId(), 316, 309, 27, 630, Font.PLAIN);
      write(g, "Cơ sở " + campus, 316, 354, 27, 630, Font.PLAIN);
      write(g, "Mã thẻ tạm T-" + item.getDisplayReference(), 316, 399, 26, 630, Font.PLAIN);
      write(g, "Ngày cấp " + expires.minusDays(5).format(CARD_DATE), 316, 444, 25, 630, Font.PLAIN);
      write(g, "Có hiệu lực đến " + expires.format(CARD_DATE), 316, 489, 26, 630, Font.BOLD);
      g.setColor(new Color(123, 30, 51));
      g.drawLine(48, 535, 952, 535);
      write(g, "Dùng trong thời gian chờ nhận thẻ sinh viên cấp lại.", 48, 576, 24, 900, Font.PLAIN);
    } finally {
      g.dispose();
    }
    var output = new ByteArrayOutputStream();
    ImageIO.write(card, "png", output);
    return output.toByteArray();
  }

  static BufferedImage readPortrait(byte[] bytes) throws IOException {
    try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
      var readers = ImageIO.getImageReaders(input);
      if (!readers.hasNext()) throw new IOException("Unsupported portrait");
      var reader = readers.next();
      try {
        reader.setInput(input, true, true);
        int width = reader.getWidth(0);
        int height = reader.getHeight(0);
        if (width < 2 || height < 2 || (long) width * height > 20_000_000) {
          throw new IOException("Unsupported portrait dimensions");
        }
        return reader.read(0);
      } finally {
        reader.dispose();
      }
    }
  }

  private void write(Graphics2D g, String value, int x, int y, int size, int width, int style) {
    Font font = new Font(Font.SANS_SERIF, style, size);
    int actualWidth = g.getFontMetrics(font).stringWidth(value);
    if (actualWidth > width) font = font.deriveFont((float) size * width / actualWidth);
    g.setFont(font);
    g.drawString(value, x, y);
  }
}
