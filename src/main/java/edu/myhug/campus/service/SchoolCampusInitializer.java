package edu.myhug.campus.service;

import com.fasterxml.jackson.databind.ObjectMapper;

import edu.myhug.academic.repository.AcademicSessionRepository;
import edu.myhug.campus.domain.*;
import edu.myhug.campus.repository.*;
import edu.myhug.domain.KnowledgeArticle;
import edu.myhug.repository.KnowledgeArticleRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

@Component
@Profile("local")
@Order(250)
@RequiredArgsConstructor
public class SchoolCampusInitializer implements CommandLineRunner {
    private final ObjectMapper mapper;
    private final CampusPlaceRepository places;
    private final CampusRoomRepository rooms;
    private final SchoolPublicationRepository publications;
    private final SchoolPublicationService service;
    private final AcademicSessionRepository sessions;
    private final KnowledgeArticleRepository knowledge;

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        try (var input = new ClassPathResource("data/myhug-campus.json").getInputStream()) {
            var library = knowledge.findFirstBySlugOrderByVersionNoDesc("myhug-thu-vien");
            if (library.isPresent()
                    && library.get().getVersionNo() == 1
                    && library.get().getBody().startsWith("Thư viện MyHug mở")) {
                var previous = library.get();
                previous.setStatus("ARCHIVED");
                knowledge.save(previous);
                var updated = new KnowledgeArticle();
                org.springframework.beans.BeanUtils.copyProperties(previous, updated, "articleId");
                updated.setVersionNo(2);
                updated.setStatus("PUBLISHED");
                updated.setBody(
                        "Khu tự học thư viện mở thứ Hai đến thứ Bảy 07:30–20:00. Quầy mượn/trả phục"
                            + " vụ thứ Hai đến thứ Sáu 08:00–17:00, thứ Bảy 08:00–11:30. Sinh viên"
                            + " dùng thẻ còn hiệu lực để mượn tối đa 3 đầu tài liệu trong 14 ngày."
                            + " Tài nguyên số nằm trong kho học liệu; trợ lý không tạo phiếu mượn"
                            + " hoặc gia hạn.");
                updated.setSourceUrl("/university/read/thu-vien-mo-rong");
                updated.setUpdatedAt(LocalDateTime.now());
                knowledge.save(updated);
            }
            var data = mapper.readTree(input);
            for (var node : data.path("places")) {
                var place = mapper.treeToValue(node, CampusPlace.class);
                if (!places.existsById(place.getPlaceId())) places.save(place);
            }
            places.flush();
            for (var node : data.path("rooms")) {
                var copy = node.deepCopy();
                ((com.fasterxml.jackson.databind.node.ObjectNode) copy).remove("programId");
                var room = mapper.treeToValue(copy, CampusRoom.class);
                if (!rooms.existsById(room.getRoomId())) rooms.save(room);
            }
            rooms.flush();
            for (var node : data.path("publications"))
                if (publications.findBySlug(node.path("slug").asText()).isEmpty()) {
                    var p = mapper.treeToValue(node, SchoolPublication.class);
                    p.setUpdatedAt(LocalDateTime.now());
                    publications.saveAndFlush(p);
                    service.syncKnowledge(p);
                }
            for (var publication : publications.findAll()) service.syncKnowledge(publication);
            var roomMap = new HashMap<String, String>();
            data.path("rooms")
                    .forEach(
                            n ->
                                    roomMap.put(
                                            n.path("campusId").asText()
                                                    + "|"
                                                    + n.path("programId").asText(),
                                            n.path("code").asText()));
            sessions.findAll().stream()
                    .filter(s -> s.getRoom().startsWith("P."))
                    .forEach(
                            s -> {
                                String program = s.getClassName().split("26-")[0];
                                s.setRoom(
                                        roomMap.getOrDefault(
                                                s.getCampusId() + "|" + program, "A-201"));
                                sessions.save(s);
                            });
            for (var p : places.findAll()) {
                String slug = "myhug-map-" + p.getPlaceId().toLowerCase(Locale.ROOT);
                if (knowledge.findFirstBySlugOrderByVersionNoDesc(slug).isPresent()) continue;
                var article = new KnowledgeArticle();
                article.setSlug(slug);
                article.setTitle(p.getName() + " · " + p.getCampusId());
                article.setTopic("Bản đồ cơ sở");
                article.setBody(
                        p.getDescription()
                                + "\nGiờ phục vụ: "
                                + p.getHours()
                                + "\nChỉ đường: "
                                + p.getDirections()
                                + "\nPhòng: "
                                + rooms.findByCampusIdOrderByCodeAsc(p.getCampusId()).stream()
                                        .filter(r -> r.getPlaceId().equals(p.getPlaceId()))
                                        .map(
                                                r ->
                                                        r.getCode()
                                                                + " tầng "
                                                                + r.getFloor()
                                                                + ", "
                                                                + r.getEquipment())
                                        .collect(java.util.stream.Collectors.joining("; "))
                                + "\n"
                                + "Sơ đồ chỉ dùng cho cơ sở giả định, không phải vị trí địa lý"
                                + " ngoài thực tế.");
                article.setSourceLabel("Danh mục cơ sở MyHug");
                article.setSourceUrl(
                        "/university/map?campus=" + p.getCampusId() + "&place=" + p.getPlaceId());
                article.setEffectiveFrom(LocalDate.of(2026, 9, 1));
                article.setStatus("PUBLISHED");
                article.setUpdatedAt(LocalDateTime.now());
                knowledge.save(article);
            }
        }
    }
}
