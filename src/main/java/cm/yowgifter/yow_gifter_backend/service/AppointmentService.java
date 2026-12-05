package cm.yowgifter.yow_gifter_backend.service;

import cm.yowgifter.yow_gifter_backend.domain.Appointment;
import cm.yowgifter.yow_gifter_backend.domain.Conversation;
import cm.yowgifter.yow_gifter_backend.domain.DonationImage;
import cm.yowgifter.yow_gifter_backend.domain.User;
import cm.yowgifter.yow_gifter_backend.domain.enums.AppointmentStatus;
import cm.yowgifter.yow_gifter_backend.domain.enums.DonationStatus;
import cm.yowgifter.yow_gifter_backend.domain.enums.NotificationType;
import cm.yowgifter.yow_gifter_backend.repository.*;
import cm.yowgifter.yow_gifter_backend.web.dto.AppointmentDto;
import cm.yowgifter.yow_gifter_backend.web.dto.UserPublicDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AppointmentService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 8;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AppointmentRepository appointmentRepository;
    private final ConversationRepository conversationRepository;
    private final UserRepository userRepository;
    private final DonationRepository donationRepository;
    private final DonationImageRepository donationImageRepository;
    private final NotificationService notificationService;

    public List<AppointmentDto> getMyAppointments(String userEmail) {
        User user = getUserByEmail(userEmail);
        return appointmentRepository.findUserAppointments(user.getId())
                .stream()
                .map(a -> mapToDto(a, user))
                .collect(Collectors.toList());
    }

    /**
     * Planifie (ou met à jour) le rendez-vous d'une conversation.
     * Un seul RDV par conversation (upsert).
     */
    @Transactional
    public AppointmentDto schedule(Long conversationId, Instant scheduledAt, String location, String userEmail) {
        if (scheduledAt == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La date du rendez-vous est obligatoire.");
        }
        if (location == null || location.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le lieu du rendez-vous est obligatoire.");
        }

        User user = getUserByEmail(userEmail);
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation introuvable."));

        boolean isParticipant = conversation.getDonor().getId().equals(user.getId())
                || conversation.getBeneficiary().getId().equals(user.getId());
        if (!isParticipant) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit à cette conversation.");
        }

        Appointment appointment = appointmentRepository.findByConversationId(conversationId)
                .orElseGet(() -> Appointment.builder()
                        .conversation(conversation)
                        .handoverCode(generateHandoverCode())
                        .build());

        appointment.setScheduledAt(scheduledAt);
        appointment.setLocation(location.trim());
        appointment.setStatus(AppointmentStatus.SCHEDULED);
        appointment.setReminderSent(false);
        appointment = appointmentRepository.save(appointment);

        User other = conversation.getDonor().getId().equals(user.getId())
                ? conversation.getBeneficiary()
                : conversation.getDonor();

        notificationService.create(
                other,
                NotificationType.APPOINTMENT_SCHEDULED,
                "Rendez-vous de remise planifié",
                "Un rendez-vous a été fixé pour le don \"" + conversation.getDonation().getTitle() + "\".",
                "/messages"
        );

        return mapToDto(appointment, user);
    }

    public String getHandoverCode(Long appointmentId, String userEmail) {
        User user = getUserByEmail(userEmail);
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rendez-vous introuvable."));
        verifyParticipant(appointment, user);
        return appointment.getHandoverCode();
    }

    /**
     * Confirme la remise effective avec le code fourni par le QR.
     */
    @Transactional
    public AppointmentDto confirmHandover(Long appointmentId, String code, String userEmail) {
        if (code == null || code.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le code de remise est obligatoire.");
        }

        User user = getUserByEmail(userEmail);
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rendez-vous introuvable."));

        verifyParticipant(appointment, user);

        if (appointment.getStatus() == AppointmentStatus.COMPLETED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ce rendez-vous a déjà été confirmé.");
        }
        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ce rendez-vous a été annulé.");
        }
        if (!appointment.getHandoverCode().equalsIgnoreCase(code.trim())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Code de remise invalide.");
        }

        appointment.setStatus(AppointmentStatus.COMPLETED);
        appointment.setCompletedAt(Instant.now());
        appointment = appointmentRepository.save(appointment);

        // Le don passe à GIVEN
        var donation = appointment.getConversation().getDonation();
        donation.setStatus(DonationStatus.GIVEN);
        donationRepository.save(donation);

        // Notifications aux deux participants
        Conversation conversation = appointment.getConversation();
        notificationService.create(
                conversation.getDonor(),
                NotificationType.DONATION_GIVEN,
                "Don remis avec succès",
                "Votre don \"" + donation.getTitle() + "\" a été confirmé comme remis.",
                "/profil"
        );
        notificationService.create(
                conversation.getBeneficiary(),
                NotificationType.DONATION_GIVEN,
                "Objet reçu — Merci !",
                "La remise de \"" + donation.getTitle() + "\" a été confirmée.",
                "/profil"
        );

        return mapToDto(appointment, user);
    }

    /**
     * Envoie un rappel automatique aux participants 1h avant le RDV.
     */
    @Scheduled(fixedRate = 30 * 60 * 1000) // toutes les 30 minutes
    @Transactional
    public void sendReminders() {
        Instant now = Instant.now();
        Instant threshold = now.plus(1, ChronoUnit.HOURS);
        List<Appointment> upcoming = appointmentRepository.findUpcomingForReminder(
                AppointmentStatus.SCHEDULED, now, threshold
        );

        for (Appointment appointment : upcoming) {
            Conversation c = appointment.getConversation();
            notificationService.create(
                    c.getDonor(),
                    NotificationType.APPOINTMENT_REMINDER,
                    "Rappel : rendez-vous dans moins d'1h",
                    "Votre rendez-vous pour \"" + c.getDonation().getTitle() + "\" approche.",
                    "/messages"
            );
            notificationService.create(
                    c.getBeneficiary(),
                    NotificationType.APPOINTMENT_REMINDER,
                    "Rappel : rendez-vous dans moins d'1h",
                    "Votre rendez-vous pour \"" + c.getDonation().getTitle() + "\" approche.",
                    "/messages"
            );
            appointment.setReminderSent(true);
            appointmentRepository.save(appointment);
            log.info("Rappel envoyé pour le RDV {}", appointment.getId());
        }
    }

    private void verifyParticipant(Appointment appointment, User user) {
        Conversation c = appointment.getConversation();
        boolean isParticipant = c.getDonor().getId().equals(user.getId())
                || c.getBeneficiary().getId().equals(user.getId());
        if (!isParticipant) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit à ce rendez-vous.");
        }
    }

    private String generateHandoverCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
        }
        return sb.toString();
    }

    private User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable."));
    }

    private AppointmentDto mapToDto(Appointment appointment, User currentUser) {
        Conversation c = appointment.getConversation();
        boolean isDonor = c.getDonor().getId().equals(currentUser.getId());
        User other = isDonor ? c.getBeneficiary() : c.getDonor();

        List<DonationImage> images = donationImageRepository
                .findByDonationIdOrderByCreatedAtAsc(c.getDonation().getId());
        String imageUrl = images.isEmpty() ? null : images.get(0).getImageUrl();

        UserPublicDto counterpart = UserPublicDto.builder()
                .id(other.getId())
                .username(other.getUsername())
                .firstName(other.getFirstName())
                .city(other.getCity())
                .neighborhood(other.getNeighborhood())
                .avatarUrl(other.getAvatarUrl())
                .isVerified(other.getIsVerified())
                .build();

        return AppointmentDto.builder()
                .id(appointment.getId())
                .conversationId(c.getId())
                .donationId(c.getDonation().getId())
                .donationTitle(c.getDonation().getTitle())
                .donationImageUrl(imageUrl)
                .donationStatus(c.getDonation().getStatus().name())
                .scheduledAt(appointment.getScheduledAt())
                .location(appointment.getLocation())
                .status(appointment.getStatus().name())
                .role(isDonor ? "DONOR" : "BENEFICIARY")
                .counterpart(counterpart)
                .completedAt(appointment.getCompletedAt())
                .build();
    }
}