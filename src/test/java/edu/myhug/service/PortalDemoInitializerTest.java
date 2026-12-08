package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import edu.myhug.domain.Account;
import edu.myhug.domain.AppointmentSlot;
import edu.myhug.domain.Campus;
import edu.myhug.domain.StudentAppointment;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.ApplicationAttachmentRepository;
import edu.myhug.repository.ApplicationEventRepository;
import edu.myhug.repository.AppointmentSlotRepository;
import edu.myhug.repository.KnowledgeArticleRepository;
import edu.myhug.repository.ProcedureDefinitionRepository;
import edu.myhug.repository.StudentApplicationRepository;
import edu.myhug.repository.StudentAppointmentRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PortalDemoInitializerTest {
  private final ProcedureDefinitionRepository procedures =
      mock(ProcedureDefinitionRepository.class);
  private final AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
  private final AccountRepository accounts = mock(AccountRepository.class);
  private final StudentApplicationRepository applications =
      mock(StudentApplicationRepository.class);
  private final ApplicationEventRepository events = mock(ApplicationEventRepository.class);
  private final StudentAppointmentRepository appointments =
      mock(StudentAppointmentRepository.class);
  private final KnowledgeArticleRepository articles = mock(KnowledgeArticleRepository.class);
  private final ApplicationAttachmentRepository attachments =
      mock(ApplicationAttachmentRepository.class);
  private final ResultPdfService pdfService = mock(ResultPdfService.class);

  @Test
  void movesExpiredDemoAppointmentToTheNextAvailableSlot() {
    var initializer =
        new PortalDemoInitializer(
            procedures,
            slots,
            accounts,
            applications,
            events,
            appointments,
            articles,
            attachments,
            pdfService);
    var campus = new Campus();
    campus.setCampusId("cs1");
    var student = new Account();
    student.setAccountId(5L);
    student.setCampus(campus);

    String note = "Lịch mẫu MyHug: trao đổi về thủ tục và kế hoạch học tập.";
    var existing = new StudentAppointment();
    existing.setStudentId(student.getAccountId());
    existing.setSlotId(17L);
    existing.setNote(note);
    existing.setStatus("BOOKED");
    var oldSlot = new AppointmentSlot();
    oldSlot.setActive(true);
    oldSlot.setStartsAt(LocalDateTime.now().minusDays(1));
    var nextSlot = new AppointmentSlot();
    nextSlot.setSlotId(23L);
    nextSlot.setActive(true);
    nextSlot.setStartsAt(LocalDateTime.now().plusDays(1));

    when(appointments.findByStudentIdOrderByCreatedAtDesc(student.getAccountId()))
        .thenReturn(List.of(existing));
    when(slots.findById(17L)).thenReturn(Optional.of(oldSlot));
    when(slots.findByCampusIdAndActiveTrueAndStartsAtAfterOrderByStartsAtAsc(
            eq("cs1"), any(LocalDateTime.class)))
        .thenReturn(List.of(nextSlot));

    initializer.ensureUpcomingSampleAppointment(student, note);

    assertEquals(23L, existing.getSlotId());
    verify(appointments).save(existing);
  }
}
