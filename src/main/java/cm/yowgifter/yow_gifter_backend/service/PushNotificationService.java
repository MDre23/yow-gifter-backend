package cm.yowgifter.yow_gifter_backend.service;

import cm.yowgifter.yow_gifter_backend.domain.PushSubscription;
import cm.yowgifter.yow_gifter_backend.repository.PushSubscriptionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import nl.martijndwars.webpush.Notification;
import nl.martijndwars.webpush.PushService;
import org.bouncycastle.jce.provider.BouncyCastleProvider; // <-- Nouvel import
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.security.Security; // <-- Nouvel import
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PushNotificationService {

    private final PushSubscriptionRepository repository;

    @Value("${app.push.public-key}")
    private String publicKey;

    @Value("${app.push.private-key}")
    private String privateKey;

    @Value("${app.push.subject}")
    private String subject;

    private PushService pushService;

    @PostConstruct
    public void init() throws Exception {
        // On enregistre manuellement BouncyCastle s'il n'est pas déjà chargé
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
        
        this.pushService = new PushService(publicKey, privateKey, subject);
    }

    @Async
    public void sendPush(Long userId, String title, String body, String link) {
        List<PushSubscription> subs = repository.findByUserId(userId);
        String payload = String.format("{\"title\":\"%s\",\"body\":\"%s\",\"link\":\"%s\"}", title, body, link);

        for (PushSubscription sub : subs) {
            try {
                Notification notification = new Notification(sub.getEndpoint(), sub.getP256dh(), sub.getAuth(), payload.getBytes());
                pushService.send(notification);
            } catch (Exception e) {
                log.warn("Failed to send push to {}: {}", sub.getEndpoint(), e.getMessage());
            }
        }
    }
}