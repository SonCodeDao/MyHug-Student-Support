package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import edu.myhug.domain.*;
import edu.myhug.repository.*;
import edu.myhug.web.PortalText;
import edu.myhug.web.SessionUser;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.*;

class AppointmentServiceTest {
    @Test
    void aBookedSlotCannotBeBookedAgain() {
        var f = new Fixture();
        when(f.appointments.existsBySlotIdAndStatus(10L, "BOOKED")).thenReturn(true);
        assertThrows(
                IllegalArgumentException.class,
                () -> f.service.book(10L, "Study advice", "", "CAMPUS", null, f.student));
    }

    @Test
    void bookingsCannotCrossCampusBoundaries() {
        var f = new Fixture();
        f.slot.setCampusId("cs2");
        assertThrows(
                IllegalArgumentException.class,
                () -> f.service.book(10L, "Study advice", "", "CAMPUS", null, f.student));
    }

    @Test
    void twoDifferentAdvisorsCannotBeBookedAtOverlappingTimes() {
        var f = new Fixture();
        var old = new StudentAppointment();
        old.setAppointmentId(20L);
        old.setSlotId(11L);
        old.setStatus("BOOKED");
        when(f.appointments.findByStudentIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(old));
        var other = new AppointmentSlot();
        other.setStartsAt(f.slot.getStartsAt().plusMinutes(10));
        other.setEndsAt(f.slot.getEndsAt().plusMinutes(10));
        when(f.slots.findById(11L)).thenReturn(Optional.of(other));
        assertThrows(
                IllegalArgumentException.class,
                () -> f.service.book(10L, "Study advice", "", "CAMPUS", null, f.student));
        verify(f.appointments, never()).save(any());
    }

    @Test
    void anAppointmentCannotBeMarkedCompleteBeforeItStarts() {
        var f = new Fixture();
        var b = new StudentAppointment();
        b.setAppointmentId(20L);
        b.setSlotId(10L);
        b.setStatus("BOOKED");
        when(f.appointments.findById(20L)).thenReturn(Optional.of(b));
        when(f.slots.findById(10L)).thenReturn(Optional.of(f.slot));
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        f.service.outcome(
                                20L,
                                "COMPLETED",
                                "Appointment completed successfully",
                                new SessionUser(3L, "staff", "Staff", "STAFF", "cs1")));
    }

    @Test
    void cancellingAnAppointmentNotifiesTheAdvisor() {
        var f = new Fixture();
        var booking = new StudentAppointment();
        booking.setAppointmentId(20L);
        booking.setSlotId(10L);
        booking.setStudentId(1L);
        booking.setTopic("Study plan consultation");
        booking.setStatus("BOOKED");
        f.slot.setStaffId(8L);
        when(f.appointments.findById(20L)).thenReturn(Optional.of(booking));
        when(f.slots.findById(10L)).thenReturn(Optional.of(f.slot));

        f.service.cancel(20L, f.student);

        assertEquals("CANCELLED", booking.getStatus());
        var saved = org.mockito.ArgumentCaptor.forClass(Notification.class);
        verify(f.notifications, times(2)).save(saved.capture());
        assertTrue(
                saved.getAllValues().stream()
                        .anyMatch(
                                n ->
                                        "/staff/workspace?view=appointments"
                                                .equals(n.getActionUrl())));
    }

    private static class Fixture {
        final AppointmentSlotRepository slots = mock(AppointmentSlotRepository.class);
        final StudentAppointmentRepository appointments = mock(StudentAppointmentRepository.class);
        final AccountRepository accounts = mock(AccountRepository.class);
        final NotificationRepository notifications = mock(NotificationRepository.class);
        final StudentEmailNotificationService studentEmails =
                mock(StudentEmailNotificationService.class);
        final AppointmentService service =
                new AppointmentService(
                        slots, appointments, accounts, notifications, new PortalText(), studentEmails);
        final SessionUser student = new SessionUser(1L, "student", "Demo", "STUDENT", "cs1");
        final AppointmentSlot slot = new AppointmentSlot();

        Fixture() {
            slot.setSlotId(10L);
            slot.setCampusId("cs1");
            slot.setActive(true);
            slot.setStartsAt(LocalDateTime.now().plusDays(1));
            slot.setEndsAt(slot.getStartsAt().plusMinutes(30));
            when(slots.lockById(10L)).thenReturn(Optional.of(slot));
            when(accounts.lockByAccountId(1L)).thenReturn(Optional.of(new Account()));
        }
    }
}
