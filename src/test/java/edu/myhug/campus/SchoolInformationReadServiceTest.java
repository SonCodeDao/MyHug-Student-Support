package edu.myhug.campus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import edu.myhug.academic.service.SchoolQuestionPolicy.Intent;
import edu.myhug.campus.domain.*;
import edu.myhug.campus.service.*;
import edu.myhug.repository.*;
import edu.myhug.web.SessionUser;

import org.junit.jupiter.api.Test;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

class SchoolInformationReadServiceTest {
    final SchoolPublicationService publications = mock(SchoolPublicationService.class);
    final CampusRepository campuses = mock(CampusRepository.class);
    final SchoolDirectoryService directory = mock(SchoolDirectoryService.class);
    final KnowledgeArticleRepository knowledge = mock(KnowledgeArticleRepository.class);
    final SchoolInformationReadService service;

    SchoolInformationReadServiceTest() throws Exception {
        service =
                new SchoolInformationReadService(
                        publications,
                        campuses,
                        directory,
                        knowledge,
                        new CampusWayfindingService(
                                directory,
                                campuses,
                                knowledge,
                                new com.fasterxml.jackson.databind.ObjectMapper()));
    }

    final SessionUser user = new SessionUser(2L, "student2", "Demo", "STUDENT", "cs2");

    SchoolPublication event(String title, LocalDate date) {
        var p = new SchoolPublication();
        p.setTitle(title);
        p.setSlug(title);
        p.setStartsAt(date.atTime(9, 0));
        p.setEndsAt(date.atTime(11, 0));
        p.setDeadline(date.minusDays(1).atTime(17, 0));
        p.setCampusId("cs2");
        p.setPlaceId("cs2-A");
        return p;
    }

    @Test
    void nextWeekEventsAreReadFromCalendarAndScopedToCurrentCampus() {
        var monday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        var first = event("Tuần tới", monday);
        var later = event("Ngoài khoảng", monday.plusWeeks(2));
        when(publications.list("EVENT", "", "", "cs2")).thenReturn(List.of(first, later));
        when(directory.places("cs2")).thenReturn(List.of());
        var reply = service.answer(Intent.EVENTS, user, "Sự kiện tuần tới cơ sở của tôi");
        assertTrue(reply.text().contains("**Tuần tới**"));
        assertFalse(reply.text().contains("Ngoài khoảng"));
        verify(publications).list("EVENT", "", "", "cs2");
    }

    @Test
    void roadmapDistinguishesPlannedFromWorkInProgress() {
        var plan = event("Thư viện", LocalDate.of(2027, 1, 5));
        plan.setEndsAt(LocalDateTime.of(2027, 3, 31, 17, 0));
        plan.setPhase("PLANNED");
        plan.setProgress(0);
        plan.setOwner("Ban cơ sở");
        var active = event("Liên thông", LocalDate.of(2026, 11, 10));
        active.setEndsAt(LocalDateTime.of(2027, 2, 28, 17, 0));
        active.setPhase("IN_PROGRESS");
        active.setProgress(35);
        active.setOwner("Phòng CTSV");
        when(publications.list("ROADMAP", "", "", "")).thenReturn(List.of(plan, active));
        var text = service.answer(Intent.ROADMAP, user, "Kế hoạch năm 2027").text();
        assertTrue(text.contains("Dự kiến"));
        assertTrue(text.contains("Đang triển khai"));
        assertTrue(text.contains("35%"));
    }

    @Test
    void roomLookupRetainsCampusAndFloor() {
        var room = new CampusRoom();
        room.setCode("A-201");
        room.setPlaceId("cs2-A");
        room.setFloor(2);
        room.setCapacity(40);
        room.setEquipment("Máy tính");
        var place = new CampusPlace();
        place.setPlaceId("cs2-A");
        place.setName("Tòa A");
        place.setDirections("Rẽ trái");
        when(directory.rooms("cs2")).thenReturn(List.of(room));
        when(directory.places("cs2")).thenReturn(List.of(place));
        var reply = service.answer(Intent.MAP, user, "Phòng A201 ở đâu");
        assertTrue(reply.text().contains("A-201"));
        assertTrue(reply.text().contains("Tầng 2"));
        assertTrue(reply.text().contains("Rẽ trái"));
        verify(directory).rooms("cs2");
    }
}
