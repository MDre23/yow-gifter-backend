package cm.yowgifter.yow_gifter_backend.service;

import cm.yowgifter.yow_gifter_backend.domain.Conversation;
import cm.yowgifter.yow_gifter_backend.domain.DonationImage;
import cm.yowgifter.yow_gifter_backend.domain.Message;
import cm.yowgifter.yow_gifter_backend.domain.User;
import cm.yowgifter.yow_gifter_backend.domain.enums.NotificationType;
import cm.yowgifter.yow_gifter_backend.repository.ConversationRepository;
import cm.yowgifter.yow_gifter_backend.repository.DonationImageRepository;
import cm.yowgifter.yow_gifter_backend.repository.MessageRepository;
import cm.yowgifter.yow_gifter_backend.repository.UserRepository;
import cm.yowgifter.yow_gifter_backend.web.dto.ConversationDto;
import cm.yowgifter.yow_gifter_backend.web.dto.MessageDto;
import cm.yowgifter.yow_gifter_backend.web.dto.UserPublicDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j // Pour pouvoir logger proprement
public class MessagingService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final DonationImageRepository donationImageRepository;
    private final NotificationService notificationService;

    public List<ConversationDto> getUserConversations(String userEmail) {
        User user = getUserByEmail(userEmail);
        List<Conversation> conversations = conversationRepository.findUserConversations(user.getId());

        List<ConversationDto> dtos = new ArrayList<>();
        for (Conversation c : conversations) {
            User contact = c.getDonor().getId().equals(user.getId()) ? c.getBeneficiary() : c.getDonor();
            List<Message> msgs = messageRepository.findByConversationIdOrderBySentAtAsc(c.getId());
            Message lastMsg = msgs.isEmpty() ? null : msgs.get(msgs.size() - 1);
            List<DonationImage> images = donationImageRepository.findByDonationIdOrderByCreatedAtAsc(c.getDonation().getId());
            String imageUrl = images.isEmpty() ? null : images.get(0).getImageUrl();

            UserPublicDto contactPublic = UserPublicDto.builder()
                    .id(contact.getId())
                    .username(contact.getUsername())
                    .firstName(contact.getFirstName())
                    .city(contact.getCity())
                    .neighborhood(contact.getNeighborhood())
                    .avatarUrl(contact.getAvatarUrl())
                    .isVerified(contact.getIsVerified())
                    .build();

            dtos.add(ConversationDto.builder()
                    .id(c.getId())
                    .donationId(c.getDonation().getId())
                    .donationTitle(c.getDonation().getTitle())
                    .donationImageUrl(imageUrl)
                    .donationStatus(c.getDonation().getStatus().name())
                    .donorId(c.getDonor().getId())
                    .donorName(c.getDonor().getFirstName() != null ? c.getDonor().getFirstName() : c.getDonor().getUsername())
                    .beneficiaryId(c.getBeneficiary().getId())
                    .beneficiaryName(c.getBeneficiary().getFirstName() != null ? c.getBeneficiary().getFirstName() : c.getBeneficiary().getUsername())
                    .contact(contactPublic)
                    .lastMessage(lastMsg != null ? lastMsg.getContent() : "")
                    .lastMessageAt(lastMsg != null ? lastMsg.getSentAt() : c.getCreatedAt())
                    .createdAt(c.getCreatedAt())
                    .build());
        }
        return dtos;
    }

    @Transactional
    public List<MessageDto> getMessages(Long conversationId, String userEmail) {
        Conversation conversation = getConversationAndVerifyAccess(conversationId, userEmail);
        User user = getUserByEmail(userEmail);

        List<Message> messages = messageRepository.findByConversationIdOrderBySentAtAsc(conversation.getId());
        
        boolean updated = false;
        for (Message m : messages) {
            if (!m.getSender().getId().equals(user.getId()) && !m.getIsRead()) {
                m.setIsDelivered(true);
                m.setIsRead(true);
                updated = true;
            }
        }
        if (updated) {
            messageRepository.saveAll(messages);
        }

        return messages.stream()
                .map(m -> MessageDto.builder()
                        .id(m.getId())
                        .conversationId(m.getConversation().getId())
                        .senderId(m.getSender().getId())
                        .senderName(m.getSender().getFirstName() != null ? m.getSender().getFirstName() : m.getSender().getUsername())
                        .content(m.getContent())
                        .sentAt(m.getSentAt())
                        .isMine(m.getSender().getId().equals(user.getId()))
                        .isDelivered(m.getIsDelivered())
                        .isRead(m.getIsRead())
                        .build())
                .collect(Collectors.toList());
    }

    @Transactional
    public MessageDto sendMessage(Long conversationId, String content, String userEmail) {
        if (content == null || content.trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le contenu du message ne peut pas être vide.");
        }

        Conversation conversation = getConversationAndVerifyAccess(conversationId, userEmail);
        User sender = getUserByEmail(userEmail);

        Message message = Message.builder()
                .conversation(conversation)
                .sender(sender)
                .content(content.trim())
                .isDelivered(false)
                .isRead(false)
                .build();

        // 1. On sauvegarde le message d'abord
        message = messageRepository.save(message);

        // 2. On tente d'envoyer la notification (sans bloquer si ça échoue)
        try {
            User recipient = conversation.getDonor().getId().equals(sender.getId()) 
                             ? conversation.getBeneficiary() 
                             : conversation.getDonor();
                             
            notificationService.create(
                    recipient,
                    NotificationType.NEW_MESSAGE,
                    "Nouveau message",
                    (sender.getFirstName() != null ? sender.getFirstName() : sender.getUsername()) + " vous a envoyé un message.",
                    "/messages?conv=" + conversation.getId()
            );
        } catch (Exception e) {
            log.error("Impossible d'envoyer la notification, mais le message est sauvegardé.", e);
        }

        return MessageDto.builder()
                .id(message.getId())
                .conversationId(conversation.getId())
                .senderId(sender.getId())
                .senderName(sender.getFirstName() != null ? sender.getFirstName() : sender.getUsername())
                .content(message.getContent())
                .sentAt(message.getSentAt())
                .isMine(true)
                .isDelivered(false)
                .isRead(false)
                .build();
    }

    private Conversation getConversationAndVerifyAccess(Long conversationId, String userEmail) {
        Conversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation introuvable."));

        User user = getUserByEmail(userEmail);

        boolean isParticipant = conversation.getDonor().getId().equals(user.getId()) ||
                                conversation.getBeneficiary().getId().equals(user.getId());

        if (!isParticipant) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès interdit à cette conversation privée.");
        }

        return conversation;
    }

    private User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable."));
    }
}