package edu.myhug.campus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import edu.myhug.academic.repository.AcademicCourseRepository;
import edu.myhug.campus.domain.*;
import edu.myhug.campus.repository.*;
import edu.myhug.campus.service.*;
import edu.myhug.domain.Account;
import edu.myhug.repository.*;
import edu.myhug.web.SessionUser;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.time.*;
import java.util.*;

class SchoolCampusTest {
    final SchoolPublicationRepository publications = mock(SchoolPublicationRepository.class);
    final EventRegistrationRepository registrations = mock(EventRegistrationRepository.class);
    final AccountRepository accounts = mock(AccountRepository.class);
    final SchoolPublicationService service =
            new SchoolPublicationService(
                    publications,
                    registrations,
                    mock(CampusPlaceRepository.class),
                    mock(CampusRepository.class),
                    mock(AcademicCourseRepository.class),
                    accounts,
                    mock(KnowledgeArticleRepository.class));
    final SessionUser student = new SessionUser(1L, "demo", "Demo", "STUDENT", "cs1");

    SchoolPublication event() {
        var e = new SchoolPublication();
        e.setPublicationId(8L);
        e.setKind("EVENT");
        e.setStatus("PUBLISHED");
        e.setStartsAt(LocalDateTime.now().plusDays(3));
        e.setEndsAt(LocalDateTime.now().plusDays(3).plusHours(2));
        e.setDeadline(LocalDateTime.now().plusDays(2));
        e.setCapacity(1);
        when(publications.lockById(8L)).thenReturn(Optional.of(e));
        var a = new Account();
        a.setAccountId(1L);
        a.setRole("STUDENT");
        when(accounts.findById(1L)).thenReturn(Optional.of(a));
        when(registrations.findByEventIdAndAccountId(8L, 1L)).thenReturn(Optional.empty());
        return e;
    }

    @Test
    void fullEventsCannotOverbook() {
        event();
        when(registrations.countByEventIdAndStatus(8L, "REGISTERED")).thenReturn(1L);
        assertThrows(IllegalArgumentException.class, () -> service.register(8L, student));
        verify(registrations, never()).save(any());
    }

    @Test
    void duplicateClosedAndWithdrawnEventsCannotRegister() {
        var e = event();
        var r = new EventRegistration();
        r.setStatus("REGISTERED");
        when(registrations.findByEventIdAndAccountId(8L, 1L)).thenReturn(Optional.of(r));
        assertThrows(IllegalArgumentException.class, () -> service.register(8L, student));
        when(registrations.findByEventIdAndAccountId(8L, 1L)).thenReturn(Optional.empty());
        e.setDeadline(LocalDateTime.now().minusHours(1));
        assertThrows(IllegalArgumentException.class, () -> service.register(8L, student));
        e.setDeadline(LocalDateTime.now().plusDays(1));
        e.setStatus("ARCHIVED");
        assertThrows(IllegalArgumentException.class, () -> service.register(8L, student));
        verify(registrations, never()).save(any());
    }

    @Test
    void cancellationUsesAuthenticatedAccountAndAllowsReRegistration() {
        event();
        var r = new EventRegistration();
        r.setAccountId(1L);
        r.setEventId(8L);
        r.setStatus("REGISTERED");
        when(registrations.findByEventIdAndAccountId(8L, 1L)).thenReturn(Optional.of(r));
        service.cancel(8L, student);
        assertEquals("CANCELLED", r.getStatus());
        service.register(8L, student);
        assertEquals("REGISTERED", r.getStatus());
        verify(registrations, times(2)).save(r);
        verify(registrations, never()).findById(any());
    }

    @Test
    void officialLinksRejectScriptsAndSpoofedHosts() {
        assertTrue(SchoolSourceLinks.allowed("https://code.visualstudio.com/download"));
        assertTrue(SchoolSourceLinks.allowed("/university/map?campus=cs1"));
        for (String url :
                List.of(
                        "javascript:alert(1)",
                        "//evil.example",
                        "/university-evil",
                        "https://code.visualstudio.com.evil.example/download",
                        "https://user@code.visualstudio.com/download",
                        "http://code.visualstudio.com/download"))
            assertFalse(SchoolSourceLinks.allowed(url), url);
    }

    @Test
    void malformedHttpsLinksFailValidationWithoutCrashing() {
        assertFalse(SchoolSourceLinks.allowed("https:broken"));
        assertTrue(SchoolSourceLinks.allowed("https://CODE.VISUALSTUDIO.COM/download"));
    }

    @Test
    void privateDraftCannotBeOpenedAsPublicArticle() {
        var p = new SchoolPublication();
        p.setStatus("DRAFT");
        when(publications.findBySlug("draft")).thenReturn(Optional.of(p));
        assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> service.published("draft"));
    }

    @Test
    void campusCorpusHasWorkingReferencesAndResourcesForAllPrograms() throws Exception {
        var mapper = new ObjectMapper();
        var d = mapper.readTree(new ClassPathResource("data/myhug-campus.json").getInputStream());
        var academic =
                mapper.readTree(new ClassPathResource("data/myhug-school.json").getInputStream());
        assertEquals(20, d.path("places").size());
        assertEquals(16, d.path("rooms").size());
        assertEquals(53, d.path("publications").size());
        var places = new HashSet<String>();
        d.path("places").forEach(p -> assertTrue(places.add(p.path("placeId").asText())));
        var courseCodes = new HashSet<String>();
        academic.path("courses").forEach(c -> courseCodes.add(c.path("code").asText()));
        for (var r : d.path("rooms")) assertTrue(places.contains(r.path("placeId").asText()));
        var slugs = new HashSet<String>();
        int pdf = 0;
        for (var p : d.path("publications")) {
            assertTrue(slugs.add(p.path("slug").asText()));
            assertTrue(p.path("body").asText().length() > 100);
            if (p.has("placeId")) assertTrue(places.contains(p.path("placeId").asText()));
            if (p.has("courseCode"))
                assertTrue(courseCodes.contains(p.path("courseCode").asText()));
            if (p.has("externalUrl"))
                assertTrue(SchoolSourceLinks.allowed(p.path("externalUrl").asText()));
            if (p.path("format").asText().equals("PDF")) pdf++;
        }
        assertEquals(20, pdf);
    }
}
