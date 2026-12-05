package edu.myhug.campus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;

import edu.myhug.campus.domain.*;
import edu.myhug.campus.service.*;
import edu.myhug.domain.KnowledgeArticle;
import edu.myhug.repository.*;

import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;

import java.util.*;

class CampusWayfindingServiceTest {
    final SchoolDirectoryService directory = mock(SchoolDirectoryService.class);
    final CampusRepository campuses = mock(CampusRepository.class);
    final KnowledgeArticleRepository knowledge = mock(KnowledgeArticleRepository.class);
    CampusWayfindingService service;
    KnowledgeArticle source;

    @BeforeEach
    void setup() throws Exception {
        var mapper = new ObjectMapper();
        service = new CampusWayfindingService(directory, campuses, knowledge, mapper);
        var corpus =
                mapper.readTree(new ClassPathResource("data/myhug-campus.json").getInputStream());
        for (String campus : List.of("cs1", "cs2")) {
            var places = new ArrayList<CampusPlace>();
            var rooms = new ArrayList<CampusRoom>();
            for (var node : corpus.path("places"))
                if (node.path("campusId").asText().equals(campus))
                    places.add(mapper.treeToValue(node, CampusPlace.class));
            for (var node : corpus.path("rooms"))
                if (node.path("campusId").asText().equals(campus)) {
                    var copy = node.deepCopy();
                    ((com.fasterxml.jackson.databind.node.ObjectNode) copy).remove("programId");
                    rooms.add(mapper.treeToValue(copy, CampusRoom.class));
                }
            when(directory.places(campus)).thenReturn(places);
            when(directory.rooms(campus)).thenReturn(rooms);
        }
        source = new KnowledgeArticle();
        source.setArticleId(10L);
        source.setSourceUrl("/university/map");
        source.setTitle("Bản đồ");
        when(knowledge.findFirstBySlugOrderByVersionNoDesc(anyString()))
                .thenReturn(Optional.of(source));
    }

    @Test
    void sameFloorRoomRouteOpensTheCorrectCampusFloorAndOrigin() {
        var r = service.answer("cs2", "Từ phòng A201 đến A202");
        assertTrue(r.text().contains("Từ phòng **A-201**"));
        assertTrue(r.text().contains("Tầng 2"));
        String url = r.sources().get(0).getSourceUrl();
        assertTrue(url.contains("campus=cs2"));
        assertTrue(url.contains("room=A-202"));
        assertTrue(url.contains("from=A-201"));
        assertTrue(url.contains("route=1"));
        assertEquals(
                "/university/map",
                source.getSourceUrl(),
                "Never mutate the managed knowledge entity for a response link");
    }

    @Test
    void nearbyToiletUsesTheAnchorRoomFloorAndNoExteriorExit() {
        var r = service.answer("cs1", "Nhà vệ sinh gần phòng A201");
        String url = r.sources().get(0).getSourceUrl();
        assertTrue(url.contains("floor=2"));
        assertTrue(url.contains("point=wc"));
        assertTrue(url.contains("from=A-201"));
        assertTrue(r.text().contains("không có cửa đi thẳng ra khuôn viên"));
    }

    @Test
    void toiletWithoutBuildingAsksForLocationInsteadOfPretendingGps() {
        var r = service.answer("cs1", "WC gần tôi ở đâu");
        assertTrue(r.text().contains("tòa nào"));
        assertTrue(r.sources().isEmpty());
    }

    @Test
    void crossBuildingRouteGoesDownBeforeLeavingTheOrigin() {
        var r = service.answer("cs1", "Từ A201 đến B301");
        assertTrue(r.text().contains("xuống **tầng trệt**"));
        assertTrue(r.text().contains("Tòa B"));
        assertTrue(r.sources().get(0).getSourceUrl().contains("floor=3"));
    }

    @Test
    void namedFacilityAfterRoomBecomesDestination() {
        var r = service.answer("cs1", "Từ A201 đến thư viện");
        assertTrue(r.text().contains("xuống **tầng trệt**"));
        assertTrue(r.sources().get(0).getSourceUrl().contains("place=cs1-LIB"));
    }

    @Test
    void originFacilityIsKeptInsteadOfStartingAgainAtTheGate() {
        var r = service.answer("cs1", "Từ thư viện đến phòng A201");
        assertTrue(r.text().contains("Từ **Thư viện"));
        assertFalse(r.text().contains("Nếu bắt đầu từ **cổng chính**"));
    }

    @Test
    void destinationFacilityAndDestinationFloorTakePrecedence() {
        assertTrue(
                service.answer("cs1", "Từ thư viện đến căng tin")
                        .sources()
                        .get(0)
                        .getSourceUrl()
                        .contains("place=cs1-CAFE"));
        var r = service.answer("cs1", "Từ A201 tầng 2 đến B301 tầng 3");
        assertTrue(r.sources().get(0).getSourceUrl().contains("floor=3"));
    }

    @Test
    void singleStoreyFacilityDoesNotInventElevators() {
        var r = service.answer("cs1", "Thang máy trung tâm hỗ trợ ở đâu");
        assertTrue(r.text().contains("không có thang máy"));
    }

    @Test
    void unknownRoomAndWrongFloorAreNotInvented() {
        assertTrue(service.answer("cs1", "Đến A999").text().contains("Chưa tìm thấy"));
        assertTrue(service.answer("cs1", "Phòng A201 tầng 1").text().contains("không phải tầng 1"));
    }

    @Test
    void outdoorAmenitiesLinkToTheirActualMarker() {
        var r = service.answer("cs2", "ATM ở đâu");
        assertTrue(r.text().contains("phía đông"));
        assertTrue(r.sources().get(0).getSourceUrl().contains("poi=atm"));
    }

    @Test
    void doesNotClaimAWalkingRouteBetweenCampuses() {
        assertTrue(
                service.answer("cs2", "Từ Central cs1 đến Riverside cs2")
                        .text()
                        .contains("hai khuôn viên riêng"));
    }
}
