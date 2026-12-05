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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MessagingService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final DonationImageRepository donationImageRepository;
    private final NotificationService notificationService; // Ajout du service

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
        
        // Marquer les messages de l'autre personne comme lus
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
                        .senderName(m.getSender().getFirstName())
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

        message = messageRepository.save(message);

        // Envoi de la notification au destinataire
        User recipient = conversation.getDonor().getId().equals(sender.getId()) 
                         ? conversation.getBeneficiary() 
                         : conversation.getDonor();
                         
        notificationService.create(
                recipient,
                NotificationType.NEW_MESSAGE,
                "Nouveau message",
                sender.getFirstName() + " vous a envoyé un message.",
                "/messages"
        );

        return MessageDto.builder()
                .id(message.getId())
                .conversationId(conversation.getId())
                .senderId(sender.getId())
                .senderName(sender.getFirstName())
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