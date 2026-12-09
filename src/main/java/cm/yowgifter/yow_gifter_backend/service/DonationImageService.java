package cm.yowgifter.yow_gifter_backend.service;

import cm.yowgifter.yow_gifter_backend.domain.Donation;
import cm.yowgifter.yow_gifter_backend.domain.DonationImage;
import cm.yowgifter.yow_gifter_backend.domain.User;
import cm.yowgifter.yow_gifter_backend.repository.DonationImageRepository;
import cm.yowgifter.yow_gifter_backend.repository.DonationRepository;
import cm.yowgifter.yow_gifter_backend.repository.UserRepository;
import cm.yowgifter.yow_gifter_backend.web.exception.BusinessException;
import cm.yowgifter.yow_gifter_backend.web.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class DonationImageService {

    private static final long MAX_IMAGE_SIZE_BYTES = 5L * 1024L * 1024L;

    private final DonationImageRepository donationImageRepository;
    private final DonationRepository donationRepository;
    private final UserRepository userRepository;

    @Transactional
    public void addImages(Long donationId, List<MultipartFile> files, String userEmail) {
        Donation donation = getDonationAndVerifyOwnership(donationId, userEmail);

        if (files == null || files.isEmpty()) {
            throw new BusinessException("Aucun fichier fourni.");
        }

        long existingCount = donationImageRepository.countByDonationId(donationId);
        if (existingCount + files.size() > 2) {
            throw new BusinessException(
                    "Règle de sobriété (REQ-F04) enfreinte : Le don compte déjà " + existingCount +
                    " photo(s). L'ajout de " + files.size() + " photo(s) dépasse la limite absolue de 2 photos maximum."
            );
        }

        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                throw new BusinessException("Le fichier téléversé est vide.");
            }
            if (file.getSize() > MAX_IMAGE_SIZE_BYTES) {
                throw new BusinessException("L'image est trop lourde. La taille maximale autorisée est de 5 Mo.");
            }

            String contentType = resolveImageContentType(file);
            byte[] bytes;
            try {
                bytes = file.getBytes();
            } catch (IOException e) {
                throw new BusinessException("Impossible de lire l'image téléversée.");
            }

            DonationImage image = DonationImage.builder()
                    .donation(donation)
                    .imageUrl("/api/v1/donations/images/pending")
                    .contentType(contentType)
                    .imageData(bytes)
                    .isPrimary(existingCount == 0)
                    .build();
            image = donationImageRepository.save(image);
            image.setImageUrl("/api/v1/donations/images/" + image.getId());
            donationImageRepository.save(image);
            existingCount++;
        }
    }

    public DonationImage getImage(Long imageId) {
        return donationImageRepository.findById(imageId)
                .orElseThrow(() -> new ResourceNotFoundException("Image introuvable."));
    }

    @Transactional
    public void deleteImage(Long donationId, Long imageId, String userEmail) {
        getDonationAndVerifyOwnership(donationId, userEmail);

        DonationImage image = donationImageRepository.findById(imageId)
                .orElseThrow(() -> new ResourceNotFoundException("Photo introuvable."));

        if (!image.getDonation().getId().equals(donationId)) {
            throw new BusinessException("Cette photo n'appartient pas à cette annonce.");
        }

        donationImageRepository.delete(image);
    }

    public List<String> getImageUrlsForDonation(Long donationId) {
        return donationImageRepository.findByDonationIdOrderByCreatedAtAsc(donationId)
                .stream()
                .map(DonationImage::getImageUrl)
                .toList();
    }

    private String resolveImageContentType(MultipartFile file) {
        String rawType = file.getContentType() != null ? file.getContentType().toLowerCase(Locale.ROOT) : "";
        if (rawType.startsWith("image/jpeg") || rawType.startsWith("image/jpg")) return "image/jpeg";
        if (rawType.startsWith("image/png")) return "image/png";
        if (rawType.startsWith("image/webp")) return "image/webp";
        if (rawType.startsWith("image/gif")) return "image/gif";

        String name = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase(Locale.ROOT) : "";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".webp")) return "image/webp";
        if (name.endsWith(".gif")) return "image/gif";

        throw new BusinessException("Format d'image non supporté. Formats acceptés : JPG, PNG, WEBP ou GIF.");
    }

    private Donation getDonationAndVerifyOwnership(Long donationId, String userEmail) {
        Donation donation = donationRepository.findById(donationId)
                .orElseThrow(() -> new ResourceNotFoundException("Don introuvable."));

        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable."));

        if (!donation.getDonor().getId().equals(user.getId())) {
            throw new BusinessException("Seul le donateur propriétaire de l'annonce est autorisé à effectuer cette action.");
        }
        return donation;
    }
}