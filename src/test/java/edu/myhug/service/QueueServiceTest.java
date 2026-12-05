package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import edu.myhug.domain.Campus;
import edu.myhug.domain.CampusService;
import edu.myhug.domain.QueueTicket;
import edu.myhug.dto.QueueTicketForm;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.CampusRepository;
import edu.myhug.repository.CampusServiceRepository;
import edu.myhug.repository.CounterRepository;
import edu.myhug.repository.QueueTicketRepository;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;

class QueueServiceTest {
    @Test
    void guestTicketUsesAnOpaqueHashedAccessToken() {
        Fixture fixture = new Fixture();
        QueueTicket ticket = fixture.service.issue(fixture.form, null);

        assertNotNull(ticket.getAccessToken());
        assertEquals(64, ticket.getAccessToken().length());
        assertNotEquals(ticket.getAccessToken(), ticket.getAccessTokenHash());
        assertTrue(fixture.service.canManageTicket(ticket, ticket.getAccessToken(), null));
        assertFalse(fixture.service.canManageTicket(ticket, "wrong", null));
    }

    @Test
    void lookupRotatesTheTokenAndAValidGuestCanCancelOnlyAWaitingTicket() {
        Fixture fixture = new Fixture();
        QueueTicket ticket = fixture.service.issue(fixture.form, null);
        String oldToken = ticket.getAccessToken();
        when(fixture.tickets.findWithRelationsByTicketNumberIgnoreCase(anyString()))
                .thenReturn(Optional.of(ticket));
        when(fixture.tickets.findWithRelationsByTicketId(ticket.getTicketId()))
                .thenReturn(Optional.of(ticket));

        var access =
                fixture.service.lookupTicket(
                        ticket.getTicketNumber().toLowerCase(), fixture.form.getPhone());
        assertNotEquals(oldToken, access.accessToken());
        assertFalse(fixture.service.canManageTicket(ticket, oldToken, null));
        assertTrue(fixture.service.canManageTicket(ticket, access.accessToken(), null));

        QueueTicket cancelled =
                fixture.service.cancelTicket(ticket.getTicketId(), access.accessToken(), null);
        assertEquals("CANCELLED", cancelled.getStatus());
        assertThrows(
                IllegalArgumentException.class,
                () ->
                        fixture.service.cancelTicket(
                                ticket.getTicketId(), access.accessToken(), null));
    }

    @Test
    void lookupDoesNotRevealWhetherTheTicketCodeOrPhoneWasWrong() {
        Fixture fixture = new Fixture();
        QueueTicket ticket = fixture.service.issue(fixture.form, null);
        when(fixture.tickets.findWithRelationsByTicketNumberIgnoreCase(anyString()))
                .thenReturn(Optional.of(ticket));

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> fixture.service.lookupTicket(ticket.getTicketNumber(), "0909999999"));
        assertTrue(error.getMessage().contains("mã và số điện thoại"));
    }

    private static final class Fixture {
        private final QueueTicketRepository tickets = mock(QueueTicketRepository.class);
        private final CampusRepository campuses = mock(CampusRepository.class);
        private final CampusServiceRepository services = mock(CampusServiceRepository.class);
        private final CounterRepository counters = mock(CounterRepository.class);
        private final AccountRepository accounts = mock(AccountRepository.class);
        private final QueueService service =
                new QueueService(tickets, campuses, services, counters, accounts);
        private final QueueTicketForm form = new QueueTicketForm();

        private Fixture() {
            Campus campus = new Campus();
            campus.setCampusId("cs1");
            campus.setName("Campus Central");
            campus.setAddress("Test address");
            campus.setActive(true);
            CampusService service = new CampusService();
            service.setServiceId("sv1");
            service.setName("Học vụ");
            service.setQueueAvailable(true);
            service.setActive(true);
            when(campuses.findById("cs1")).thenReturn(Optional.of(campus));
            when(services.findById("sv1")).thenReturn(Optional.of(service));
            when(tickets.lastNumberForCampusAndDate(eq("cs1"), any(LocalDate.class))).thenReturn(0);
            when(tickets.save(any(QueueTicket.class)))
                    .thenAnswer(
                            call -> {
                                QueueTicket saved = call.getArgument(0);
                                saved.setTicketId(42L);
                                return saved;
                            });
            form.setCampusId("cs1");
            form.setServiceId("sv1");
            form.setFullName("Nguyễn Minh An");
            form.setStudentId("SVTEST0001");
            form.setBirthYear((short) 2004);
            form.setPhone("0901234567");
        }
    }
}
