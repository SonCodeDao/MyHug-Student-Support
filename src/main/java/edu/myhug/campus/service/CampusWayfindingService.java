package edu.myhug.campus.service;

import com.fasterxml.jackson.databind.*;

import edu.myhug.academic.service.SchoolQuestionPolicy;
import edu.myhug.campus.domain.*;
import edu.myhug.domain.KnowledgeArticle;
import edu.myhug.repository.*;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.util.*;
import java.util.regex.Pattern;

/** Read-only directions from verified campus layouts; no geolocation or inferred distances. */
@Service
@Transactional(readOnly = true)
public class CampusWayfindingService {
    private final SchoolDirectoryService directory;
    private final CampusRepository campuses;
    private final KnowledgeArticleRepository knowledge;
    private final JsonNode catalog;

    public CampusWayfindingService(
            SchoolDirectoryService directory,
            CampusRepository campuses,
            KnowledgeArticleRepository knowledge,
            ObjectMapper mapper)
            throws IOException {
        this.directory = directory;
        this.campuses = campuses;
        this.knowledge = knowledge;
        try (var input = new ClassPathResource("data/myhug-wayfinding.json").getInputStream()) {
            catalog = mapper.readTree(input);
        }
    }

    public SchoolInformationReadService.Reply answer(String campus, String query) {
        String q = SchoolQuestionPolicy.normalize(query);
        if ((q.contains("cs1") || q.contains("central"))
                && (q.contains("cs2") || q.contains("riverside")))
            return reply(
                    "Hai cơ sở là hai khuôn viên riêng. Mình chưa có tuyến giao thông giữa các cơ"
                            + " sở; bạn chọn cơ sở và địa điểm cần đến để mình chỉ đường bên trong"
                            + " nhé.",
                    null,
                    null);
        var places = directory.places(campus);
        var rooms = directory.rooms(campus);
        String campusName = campuses.findById(campus).map(c -> c.getName()).orElse(campus);
        var codes = new ArrayList<String>();
        var matcher = Pattern.compile("\\b([abcd])[-\\s]?(\\d{3})\\b").matcher(q);
        while (matcher.find())
            codes.add(matcher.group(1).toUpperCase(Locale.ROOT) + "-" + matcher.group(2));
        var roomList = new ArrayList<CampusRoom>();
        for (String code : codes) {
            var found = rooms.stream().filter(r -> r.getCode().equalsIgnoreCase(code)).findFirst();
            if (found.isEmpty())
                return reply(
                        "Chưa tìm thấy phòng "
                                + code
                                + " tại "
                                + campusName
                                + ". Bạn kiểm tra lại mã phòng và cơ sở nhé.",
                        null,
                        null);
            roomList.add(found.get());
        }
        CampusRoom anchor = roomList.isEmpty() ? null : roomList.get(roomList.size() - 1);
        var mentioned = places.stream().filter(p -> mentioned(q, p)).toList();
        String type =
                has(q, "wc|nha ve sinh|toilet")
                        ? "wc"
                        : has(q, "thang may|lift")
                                ? "lift"
                                : has(q, "thang bo|cau thang")
                                        ? "stairs"
                                        : has(q, "nuoc uong|tiep nuoc") ? "water" : null;
        JsonNode amenity = null;
        for (var a : catalog.path("amenities"))
            if (has(
                    q,
                    switch (a.path("id").asText()) {
                        case "bus" -> "xe buyt|bus";
                        case "assembly" -> "tap ket";
                        case "atm" -> "atm";
                        case "bike" -> "xe dap";
                        default -> "ghe nghi";
                    })) {
                amenity = a;
                break;
            }
        CampusPlace place = anchor == null ? null : byId(places, anchor.getPlaceId());
        if (place == null && !mentioned.isEmpty()) place = mentioned.get(mentioned.size() - 1);
        if (type == null && amenity == null) {
            // A named destination after a room, e.g. "từ A201 đến thư viện", takes precedence.
            var destination = Pattern.compile("(?:den|sang|ve|di toi)\\s+(.+)$").matcher(q);
            if (destination.find()
                    && !Pattern.compile("\\b[abcd][-\\s]?\\d{3}\\b")
                            .matcher(destination.group(1))
                            .find()) {
                var named =
                        places.stream().filter(p -> mentioned(destination.group(1), p)).toList();
                if (named.size() == 1) {
                    place = named.get(0);
                    anchor = null;
                }
            }
        }
        if (amenity != null) {
            String target = amenity.path("place").asText();
            place = places.stream().filter(p -> code(p).equals(target)).findFirst().orElse(null);
        }
        if (place == null) {
            return reply(
                    type != null
                            ? "Bạn đang ở tòa nào hoặc gần phòng nào? Mình cần tòa và tầng để chỉ"
                                    + " đúng "
                                    + (type.equals("wc") ? "nhà vệ sinh" : "tiện ích")
                                    + " gần bạn."
                            : "Bạn cho mình mã phòng, tên tòa hoặc địa điểm cần đến nhé: thư viện,"
                                    + " trung tâm hỗ trợ, căng tin, bãi xe… Mình chưa biết vị trí"
                                    + " hiện tại của bạn.",
                    null,
                    null);
        }
        String building = code(place);
        var buildingData = catalog.path("buildings").path(building);
        if (buildingData.isMissingNode())
            return reply(
                    "Chưa có mặt bằng chi tiết cho địa điểm này.", place, mapUrl(campus, place));
        int floor = anchor == null ? 0 : anchor.getFloor();
        var fm = Pattern.compile("tang\\s+(tret|\\d+)").matcher(q);
        while (fm.find()) floor = fm.group(1).equals("tret") ? 0 : Integer.parseInt(fm.group(1));
        if (anchor != null && type == null && floor != anchor.getFloor())
            return reply(
                    "Phòng "
                            + anchor.getCode()
                            + " thuộc tầng "
                            + anchor.getFloor()
                            + ", không phải tầng "
                            + floor
                            + ". Bạn muốn chỉ đường đến phòng này hay tìm tiện ích ở tầng "
                            + floor
                            + "?",
                    null,
                    null);
        if (floor >= buildingData.path("floors").asInt())
            return reply(
                    place.getName()
                            + " chỉ có tầng trệt"
                            + (buildingData.path("floors").asInt() > 1
                                    ? " đến tầng " + (buildingData.path("floors").asInt() - 1)
                                    : "")
                            + ". Bạn kiểm tra lại tầng cần tìm nhé.",
                    null,
                    null);
        JsonNode plan = buildingData.path("plans").get(floor), point = null;
        if (type != null) {
            for (var item : plan.path("items"))
                if (item.path("type").asText().equals(type)) {
                    point = item;
                    break;
                }
            if (point == null)
                return reply(
                        place.getName()
                                + " không có "
                                + (type.equals("lift")
                                        ? "thang máy"
                                        : type.equals("stairs") ? "thang bộ" : type)
                                + " trên mặt bằng này.",
                        place,
                        mapUrl(campus, place));
        }
        if (anchor != null && type == null)
            for (var item : plan.path("items"))
                if (item.path("id").asText().equals(anchor.getCode())) point = item;
        if (anchor == null && type == null && amenity == null) {
            for (var item : plan.path("items"))
                if (item.path("name").asText().length() > 4
                        && q.contains(SchoolQuestionPolicy.normalize(item.path("name").asText())))
                    point = item;
        }
        if (point == null && building.equals("LIB") && has(q, "muon sach|tra sach"))
            for (var item : plan.path("items"))
                if (item.path("id").asText().equals("LIB-0-0")) point = item;
        if (anchor != null && type == null && point == null)
            return reply(
                    "Phòng "
                            + anchor.getCode()
                            + " thuộc "
                            + place.getName()
                            + " · "
                            + floorName(anchor.getFloor())
                            + ". Phòng chưa có vị trí chi tiết trên mặt bằng nên mình chưa thể vẽ"
                            + " tuyến đến cửa phòng.",
                    place,
                    mapUrl(campus, place));
        var origin = roomList.isEmpty() ? null : roomList.get(0);
        CampusPlace originPlace = null;
        for (var mentionedPlace : mentioned)
            if (!mentionedPlace.getPlaceId().equals(place.getPlaceId()) && has(q, "tu|dang o")) {
                originPlace = mentionedPlace;
                break;
            }
        boolean originSpecified = roomList.size() > 1 || type != null || anchor == null;
        if (!originSpecified) origin = null;
        String target =
                amenity != null
                        ? amenity.path("name").asText()
                        : point != null ? point.path("name").asText() : place.getName();
        StringBuilder text = new StringBuilder("**" + target + " · " + campusName + "**\n\n");
        boolean outdoors = plan.path("outdoors").asBoolean() || amenity != null;
        text.append(place.getName())
                .append(outdoors ? "" : " · " + floorName(floor))
                .append(".\n\n");
        String url = mapUrl(campus, place);
        boolean sameBuilding = origin != null && origin.getPlaceId().equals(place.getPlaceId());
        if (origin != null && !sameBuilding) {
            var from = byId(places, origin.getPlaceId());
            text.append("1. Từ phòng ")
                    .append(origin.getCode())
                    .append(", ra hành lang, đi thang máy hoặc thang bộ xuống **tầng trệt** của ")
                    .append(from.getName())
                    .append(". Ra cửa nối khuôn viên.\n");
            text.append("2. Theo các lối đi nội bộ đến **")
                    .append(place.getName())
                    .append("**; chọn tòa đích trên bản đồ khuôn viên để nhận biết vị trí.\n");
        } else if (origin == null && originPlace != null) {
            text.append("Từ **")
                    .append(originPlace.getName())
                    .append("**, theo lối đi bộ nội bộ đến **")
                    .append(place.getName())
                    .append("**. Vào tòa tại tầng trệt.\n\n");
        } else if (origin == null) {
            text.append("Nếu bắt đầu từ **cổng chính**: ")
                    .append(Objects.toString(place.getDirections(), "Mở bản đồ để xác định tòa."))
                    .append("\n\n");
        }
        if (amenity != null) {
            text.append(amenity.path("description").asText());
            url += "&poi=" + amenity.path("id").asText();
        } else if (point != null) {
            if (!outdoors) {
                if (sameBuilding && origin.getFloor() == floor) {
                    text.append("Từ phòng **")
                            .append(origin.getCode())
                            .append("**, ra cửa phòng vào hành lang của ")
                            .append(floorName(floor))
                            .append(". ");
                } else if (sameBuilding) {
                    text.append("Từ phòng **")
                            .append(origin.getCode())
                            .append("**, ra hành lang ")
                            .append(floorName(origin.getFloor()))
                            .append(", đến thang máy hoặc thang bộ và ")
                            .append(floor > origin.getFloor() ? "lên " : "xuống ")
                            .append("**")
                            .append(floorName(floor))
                            .append("**. ");
                } else
                    text.append("Vào tòa ở tầng trệt. ")
                            .append(
                                    floor > 0
                                            ? "Đi thang máy hoặc thang bộ lên **"
                                                    + floorName(floor)
                                                    + "**. "
                                            : "");
                text.append(indoorDirection(point)).append("\n\n");
                if (floor > 0)
                    text.append(
                            "Tầng này không có cửa đi thẳng ra khuôn viên; muốn ra ngoài cần xuống"
                                    + " tầng trệt.\n\n");
            }
            if (anchor != null && type == null)
                text.append(anchor.getCapacity())
                        .append(" chỗ · ")
                        .append(anchor.getEquipment())
                        .append(".\n\n");
            else text.append(point.path("description").asText()).append("\n\n");
            url += "&mode=inside&floor=" + floor + "&point=" + point.path("id").asText();
            if (anchor != null && type == null) url += "&room=" + anchor.getCode();
            if (!outdoors && point.has("door")) {
                url += "&route=1";
                if (sameBuilding && origin.getFloor() == floor) url += "&from=" + origin.getCode();
            }
        } else {
            text.append(
                            "Đến lối vào tầng trệt, chọn **Xem bên trong** trên bản đồ rồi chọn"
                                    + " tầng và khu vực cần đến. Giờ hoạt động: ")
                    .append(place.getHours())
                    .append(".");
            url += "&mode=inside&floor=" + floor;
        }
        text.append("\n\nMở **bản đồ chỉ đường** bên dưới để xem vị trí")
                .append(!outdoors && point != null ? " và tuyến hành lang" : "")
                .append(
                        ". Đây là khuôn viên giả định; mình không có định vị GPS hay dữ liệu chướng"
                                + " ngại vật trực tiếp.");
        return reply(text.toString().replaceAll("\\n{3,}", "\n\n"), place, url);
    }

    private String indoorDirection(JsonNode point) {
        var door = point.path("door");
        if (!door.isArray()) return "Chọn khu vực được đánh dấu trên bản đồ.";
        String side =
                door.get(1).asInt() < 420
                        ? "phía bắc"
                        : door.get(1).asInt() > 420 ? "phía nam" : "ngay trong hành lang";
        return "Theo hành lang đến cửa **"
                + point.path("name").asText()
                + "** "
                + (side.equals("ngay trong hành lang") ? side : "ở dãy " + side)
                + "; vị trí được đánh dấu trên mặt bằng.";
    }

    private boolean mentioned(String q, CampusPlace p) {
        String c = code(p);
        String aliases =
                switch (c) {
                    case "LIB" -> "thu vien|lib|muon sach|tra sach";
                    case "HUB" -> "trung tam ho tro|hub|quay hoc vu";
                    case "CAFE" -> "cang tin|cafe";
                    case "GATE" -> "cong chinh|cong truong";
                    case "SPORT" -> "the thao|san bong";
                    case "PARK" -> "bai xe";
                    default -> "toa\\s+" + c.toLowerCase(Locale.ROOT);
                };
        return has(q, aliases);
    }

    private boolean has(String q, String aliases) {
        return Pattern.compile("\\b(?:" + aliases + ")\\b").matcher(q).find();
    }

    private String code(CampusPlace p) {
        return p.getCode() != null
                ? p.getCode()
                : p.getPlaceId().substring(p.getPlaceId().lastIndexOf('-') + 1);
    }

    private CampusPlace byId(List<CampusPlace> places, String id) {
        return places.stream().filter(p -> p.getPlaceId().equals(id)).findFirst().orElse(null);
    }

    private String floorName(int floor) {
        return floor == 0 ? "Tầng trệt" : "Tầng " + floor;
    }

    private String mapUrl(String campus, CampusPlace place) {
        return "/university/map?campus=" + campus + "&place=" + place.getPlaceId();
    }

    private SchoolInformationReadService.Reply reply(String text, CampusPlace place, String url) {
        var sources = new ArrayList<KnowledgeArticle>();
        if (place != null && url != null)
            knowledge
                    .findFirstBySlugOrderByVersionNoDesc(
                            "myhug-map-" + place.getPlaceId().toLowerCase(Locale.ROOT))
                    .filter(a -> "PUBLISHED".equals(a.getStatus()))
                    .ifPresent(
                            a -> {
                                var copy = new KnowledgeArticle();
                                org.springframework.beans.BeanUtils.copyProperties(a, copy);
                                copy.setTitle("Bản đồ chỉ đường · " + place.getName());
                                copy.setSourceUrl(url);
                                sources.add(copy);
                            });
        return new SchoolInformationReadService.Reply(text, sources);
    }
}
