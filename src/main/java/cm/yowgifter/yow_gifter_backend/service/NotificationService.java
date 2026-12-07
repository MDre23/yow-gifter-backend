package cm.yowgifter.yow_gifter_backend.service;

import cm.yowgifter.yow_gifter_backend.domain.Notification;
import cm.yowgifter.yow_gifter_backend.domain.User;
import cm.yowgifter.yow_gifter_backend.domain.enums.NotificationType;
import cm.yowgifter.yow_gifter_backend.repository.NotificationRepository;
import cm.yowgifter.yow_gifter_backend.repository.UserRepository;
import cm.yowgifter.yow_gifter_backend.web.dto.NotificationDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private static final long SSE_TIMEOUT_MS = 30L * 60L * 1000L;

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final Map<Long, SseEmitter> emitters = new ConcurrentHashMap<>();

    public List<NotificationDto> getMyNotifications(String userEmail) {
        User user = getUserByEmail(userEmail);
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(this::mapToDto)
                .collect(Collectors.toList());
    }

    public long getUnreadCount(String userEmail) {
        User user = getUserByEmail(userEmail);
        return notificationRepository.countByUserIdAndIsReadFalse(user.getId());
    }

    @Transactional
    public void markAllRead(String userEmail) {
        User user = getUserByEmail(userEmail);
        notificationRepository.markAllReadForUser(user.getId());
        broadcastRefresh(user.getId());
    }

    // NOUVEAU : Marquer comme lu par type
    @Transactional
    public void markReadByType(String userEmail, List<NotificationType> types) {
        User user = getUserByEmail(userEmail);
        int updated = notificationRepository.markReadByTypes(user.getId(), types);
        if (updated > 0) {
            broadcastRefresh(user.getId());
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Notification create(User user, NotificationType type, String title, String body, String link) {
        Notification notification = Notification.builder()
                .user(user)
                .type(type)
                .title(title)
                .body(body)
                .link(link)
                .isRead(false)
                .build();
        Notification saved = notificationRepository.save(notification);
        broadcast(user.getId(), mapToDto(saved));
        return saved;
    }

    public SseEmitter subscribe(String userEmail) {
        User user = getUserByEmail(userEmail);
        Long userId = user.getId();

        SseEmitter previous = emitters.remove(userId);
        if (previous != null) {
            try { previous.complete(); } catch (Exception ignored) {}
        }

        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        emitter.onCompletion(() -> emitters.remove(userId, emitter));
        emitter.onTimeout(() -> emitters.remove(userId, emitter));
        emitter.onError((e) -> emitters.remove(userId, emitter));
        emitters.put(userId, emitter);

        try {
            emitter.send(SseEmitter.event().name("connected").data("ok"));
        } catch (IOException e) {
            emitters.remove(userId, emitter);
        }
        return emitter;
    }

    @Scheduled(fixedRate = 25_000)
    public void heartbeat() {
        emitters.forEach((userId, emitter) -> {
            try {
                emitter.send(SseEmitter.event().name("ping").data("keep-alive"));
            } catch (IOException e) {
                emitters.remove(userId, emitter);
            }
        });
    }

    private void broadcast(Long userId, NotificationDto dto) {
        SseEmitter emitter = emitters.get(userId);
        if (emitter == null) return;
        try {
            emitter.send(SseEmitter.event().name("notification").data(dto));
        } catch (IOException e) {
            emitters.remove(userId, emitter);
        }
    }

    // NOUVEAU : Signale au frontend de rafraîchir son compteur
    private void broadcastRefresh(Long userId) {
        SseEmitter emitter = emitters.get(userId);
        if (emitter == null) return;
        try {
            NotificationDto refreshDto = NotificationDto.builder().type("REFRESH").build();
            emitter.send(SseEmitter.event().name("notification").data(refreshDto));
        } catch (IOException e) {
            emitters.remove(userId, emitter);
        }
    }

    private User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable."));
    }

    private NotificationDto mapToDto(Notification n) {
        return NotificationDto.builder()
                .id(n.getId())
                .type(n.getType().name())
                .title(n.getTitle())
                .body(n.getBody())
                .link(n.getLink())
                .isRead(n.getIsRead())
                .createdAt(n.getCreatedAt())
                .build();
    }
}