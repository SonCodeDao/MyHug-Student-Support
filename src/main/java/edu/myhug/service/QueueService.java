package edu.myhug.service;

import edu.myhug.domain.Campus;
import edu.myhug.domain.CampusService;
import edu.myhug.domain.Counter;
import edu.myhug.domain.QueueTicket;
import edu.myhug.dto.QueueBoardRow;
import edu.myhug.dto.QueueTicketForm;
import edu.myhug.repository.AccountRepository;
import edu.myhug.repository.CampusRepository;
import edu.myhug.repository.CampusServiceRepository;
import edu.myhug.repository.CounterRepository;
import edu.myhug.repository.QueueTicketRepository;
import edu.myhug.web.SessionUser;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class QueueService {
    private static final SecureRandom ACCESS_TOKEN_RANDOM = new SecureRandom();
    private final QueueTicketRepository tickets;
    private final CampusRepository campuses;
    private final CampusServiceRepository services;
    private final CounterRepository counters;
    private final AccountRepository accounts;

    @Transactional
    public synchronized QueueTicket issue(QueueTicketForm form, SessionUser user) {
        LocalDate today = LocalDate.now();
        Campus campus =
                campuses.findById(form.getCampusId())
                        .filter(Campus::isActive)
                        .orElseThrow(
                                () -> new IllegalArgumentException("Cơ sở hiện không hoạt động."));
        if (user != null
                && user.campusId() != null
                && !user.campusId().equals(campus.getCampusId())) {
            throw new IllegalArgumentException("Kiosk/phiên này đang gắn với cơ sở khác.");
        }
        CampusService service =
                services.findById(form.getServiceId())
                        .filter(CampusService::isActive)
                        .filter(CampusService::isQueueAvailable)
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Dịch vụ hiện chưa nhận lượt tại quầy."));

        int number = tickets.lastNumberForCampusAndDate(campus.getCampusId(), today) + 1;
        LocalDateTime now = LocalDateTime.now();
        QueueTicket ticket = new QueueTicket();
        ticket.setTicketNumber(
                "MH-"
                        + campus.getCampusId()
                        + "-"
                        + today.toString().replace("-", "")
                        + "-"
                        + number);
        ticket.setQueueNumber(number);
        ticket.setStudent(user == null ? null : accounts.getReferenceById(user.accountId()));
        ticket.setCampus(campus);
        ticket.setService(service);
        ticket.setFullName(form.getFullName().trim());
        ticket.setStudentId(form.getStudentId().trim().toUpperCase());
        ticket.setBirthYear(form.getBirthYear());
        ticket.setPhone(form.getPhone().trim());
        ticket.setQueueDate(today);
        ticket.setStatus("WAITING");
        ticket.setIssuedAt(now);
        return saveWithFreshAccessToken(ticket);
    }

    @Transactional(readOnly = true)
    public boolean canManageTicket(QueueTicket ticket, String accessToken, SessionUser user) {
        if (ticket == null) return false;
        if (user != null
                && user.hasRole("STUDENT")
                && ticket.getStudent() != null
                && Objects.equals(ticket.getStudent().getAccountId(), user.accountId())) {
            return true;
        }
        return hasValidAccessToken(ticket, accessToken);
    }

    @Transactional
    public TicketAccess lookupTicket(String ticketNumber, String phone) {
        String normalizedNumber =
                ticketNumber == null ? "" : ticketNumber.trim().toUpperCase(Locale.ROOT);
        QueueTicket ticket =
                tickets.findWithRelationsByTicketNumberIgnoreCase(normalizedNumber)
                        .filter(found -> sameSecret(found.getPhone(), phone))
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Không tìm thấy vé phù hợp với mã và số điện"
                                                        + " thoại."));
        QueueTicket saved = saveWithFreshAccessToken(ticket);
        return new TicketAccess(saved, saved.getAccessToken());
    }

    @Transactional
    public QueueTicket cancelTicket(long ticketId, String accessToken, SessionUser user) {
        QueueTicket ticket =
                tickets.findWithRelationsByTicketId(ticketId)
                        .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy vé."));
        if (!canManageTicket(ticket, accessToken, user)) {
            throw new IllegalArgumentException("Không xác thực được quyền truy cập vé.");
        }
        if (!"WAITING".equals(ticket.getStatus())) {
            throw new IllegalArgumentException(
                    "Chỉ có thể hủy lượt đang chờ. Lượt đã được gọi hoặc xử lý không thể hủy.");
        }
        ticket.setStatus("CANCELLED");
        return tickets.save(ticket);
    }

    private QueueTicket saveWithFreshAccessToken(QueueTicket ticket) {
        String accessToken = newAccessToken();
        ticket.setAccessTokenHash(hashAccessToken(accessToken));
        QueueTicket saved = tickets.save(ticket);
        saved.setAccessToken(accessToken);
        return saved;
    }

    private boolean hasValidAccessToken(QueueTicket ticket, String accessToken) {
        if (accessToken == null
                || !accessToken.matches("[0-9a-fA-F]{64}")
                || ticket.getAccessTokenHash() == null) return false;
        byte[] expected = ticket.getAccessTokenHash().getBytes(StandardCharsets.US_ASCII);
        byte[] supplied = hashAccessToken(accessToken).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, supplied);
    }

    private boolean sameSecret(String stored, String supplied) {
        if (stored == null || supplied == null || supplied.isBlank()) return false;
        return MessageDigest.isEqual(
                stored.trim().getBytes(StandardCharsets.UTF_8),
                supplied.trim().getBytes(StandardCharsets.UTF_8));
    }

    private String newAccessToken() {
        byte[] random = new byte[32];
        ACCESS_TOKEN_RANDOM.nextBytes(random);
        return HexFormat.of().formatHex(random);
    }

    private String hashAccessToken(String token) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable.", impossible);
        }
    }

    public record TicketAccess(QueueTicket ticket, String accessToken) {}

    @Transactional(readOnly = true)
    public List<QueueBoardRow> board(String campusId) {
        LocalDate today = LocalDate.now();
        List<QueueTicket> todayTickets =
                tickets.findByCampus_CampusIdAndQueueDateOrderByQueueNumberAsc(campusId, today);
        Map<String, Integer> openCountersByService = new HashMap<>();
        for (Counter counter : counters.findByCampus_CampusIdAndOpenTrueOrderByNameAsc(campusId)) {
            if (!counter.isPaused())
                openCountersByService.merge(counter.getService().getServiceId(), 1, Integer::sum);
        }
        Map<String, Integer> waitingAheadByService = new HashMap<>();
        java.util.ArrayList<QueueBoardRow> rows = new java.util.ArrayList<>();
        for (QueueTicket ticket : todayTickets) {
            String serviceId = ticket.getService().getServiceId();
            if (ticket.getStatus().equals("WAITING")) {
                int ahead = waitingAheadByService.getOrDefault(serviceId, 0);
                int serviceCounters = openCountersByService.getOrDefault(serviceId, 0);
                int wait =
                        serviceCounters == 0
                                ? -1
                                : (int)
                                        Math.ceil(
                                                (double) ahead
                                                        * ticket.getService().getAverageMinutes()
                                                        / serviceCounters);
                rows.add(
                        new QueueBoardRow(
                                ticket.getQueueNumber(),
                                ticket.getFullName(),
                                ticket.getBirthYear(),
                                ticket.getStudentId(),
                                "",
                                ticket.getStatus(),
                                wait));
                waitingAheadByService.merge(serviceId, 1, Integer::sum);
            } else if (ticket.getStatus().equals("CALLED")
                    || ticket.getStatus().equals("SERVING")) {
                rows.add(
                        new QueueBoardRow(
                                ticket.getQueueNumber(),
                                ticket.getFullName(),
                                ticket.getBirthYear(),
                                ticket.getStudentId(),
                                ticket.getCounter() == null ? "" : ticket.getCounter().getName(),
                                ticket.getStatus(),
                                0));
            }
        }
        return rows;
    }

    @Transactional(readOnly = true)
    public List<QueueTicket> todayForStaff(String campusId) {
        return tickets.findByCampus_CampusIdAndQueueDateOrderByQueueNumberAsc(
                campusId, LocalDate.now());
    }

    @Transactional
    public QueueTicket callNext(String campusId, String counterId) {
        if (campusId == null || campusId.isBlank()) {
            throw new IllegalArgumentException("Tài khoản chưa được gắn với cơ sở.");
        }
        Counter counter =
                counters.findById(counterId)
                        .filter(Counter::isOpen)
                        .filter(item -> !item.isPaused())
                        .filter(item -> item.getCampus().getCampusId().equals(campusId))
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Quầy hiện không thể gọi lượt."));
        if (tickets.existsByCounter_CounterIdAndQueueDateAndStatusIn(
                counterId, LocalDate.now(), List.of("CALLED", "SERVING"))) {
            throw new IllegalArgumentException(
                    "Quầy đang có lượt đã gọi hoặc đang phục vụ. Hoàn tất lượt đó trước.");
        }
        QueueTicket ticket =
                tickets.findFirstByCampus_CampusIdAndQueueDateAndStatusAndService_ServiceIdOrderByQueueNumberAsc(
                                campusId,
                                LocalDate.now(),
                                "WAITING",
                                counter.getService().getServiceId())
                        .orElseThrow(
                                () ->
                                        new IllegalArgumentException(
                                                "Không có lượt chờ phù hợp dịch vụ tại quầy."));
        ticket.setStatus("CALLED");
        ticket.setCounter(counter);
        ticket.setCalledAt(LocalDateTime.now());
        return tickets.save(ticket);
    }

    @Transactional
    public QueueTicket transition(long ticketId, String action, SessionUser operator) {
        QueueTicket ticket =
                tickets.findById(ticketId)
                        .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy lượt."));
        if (!operator.hasRole("ADMIN")
                && (operator.campusId() == null
                        || !operator.campusId().equals(ticket.getCampus().getCampusId()))) {
            throw new IllegalArgumentException("Lượt thuộc cơ sở khác.");
        }
        LocalDateTime now = LocalDateTime.now();
        switch (action) {
            case "start" -> {
                if (!ticket.getStatus().equals("CALLED"))
                    throw new IllegalArgumentException("Chỉ bắt đầu phục vụ lượt đã gọi.");
                ticket.setStatus("SERVING");
                ticket.setStartedAt(now);
            }
            case "complete" -> {
                if (!ticket.getStatus().equals("SERVING"))
                    throw new IllegalArgumentException("Chỉ hoàn tất lượt đang phục vụ.");
                ticket.setStatus("COMPLETED");
                ticket.setCompletedAt(now);
            }
            case "skip" -> {
                if (!List.of("WAITING", "CALLED").contains(ticket.getStatus()))
                    throw new IllegalArgumentException("Không thể bỏ qua lượt này.");
                ticket.setStatus("SKIPPED");
            }
            default -> throw new IllegalArgumentException("Thao tác không hợp lệ.");
        }
        return tickets.save(ticket);
    }
}
