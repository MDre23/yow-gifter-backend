package cm.yowgifter.yow_gifter_backend.service;

import cm.yowgifter.yow_gifter_backend.domain.Category;
import cm.yowgifter.yow_gifter_backend.domain.Donation;
import cm.yowgifter.yow_gifter_backend.domain.User;
import cm.yowgifter.yow_gifter_backend.domain.enums.DonationStatus;
import cm.yowgifter.yow_gifter_backend.domain.enums.RequestStatus;
import cm.yowgifter.yow_gifter_backend.repository.CategoryRepository;
import cm.yowgifter.yow_gifter_backend.repository.DonationRepository;
import cm.yowgifter.yow_gifter_backend.repository.RequestRepository;
import cm.yowgifter.yow_gifter_backend.repository.UserRepository;
import cm.yowgifter.yow_gifter_backend.web.dto.CreateDonationRequest;
import cm.yowgifter.yow_gifter_backend.web.dto.DonationDto;
import cm.yowgifter.yow_gifter_backend.web.dto.UserPublicDto;
import cm.yowgifter.yow_gifter_backend.web.exception.BusinessException;
import cm.yowgifter.yow_gifter_backend.web.exception.ResourceNotFoundException;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DonationService {

    private final DonationRepository donationRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;
    private final RequestRepository requestRepository;
    private final DonationImageService donationImageService; // <-- On injecte le service dédié

    public Page<DonationDto> getAvailableDonations(
            Long categoryId, String neighborhood, String keyword, DonationStatus status, Pageable pageable
    ) {
        Specification<Donation> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            } else {
                predicates.add(cb.notEqual(root.get("status"), DonationStatus.SUSPENDED));
            }

            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }

            if (neighborhood != null && !neighborhood.isBlank()) {
                String pattern = "%" + neighborhood.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("neighborhood")), pattern));
            }

            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)
                ));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return donationRepository.findAll(spec, pageable).map(this::mapToDonationDto);
    }

    public DonationDto getDonationById(Long id) {
        Donation donation = donationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Don introuvable avec l'identifiant : " + id));
        return mapToDonationDto(donation);
    }

    public List<DonationDto> getDonationsByDonor(String userEmail) {
        User donor = getUserByEmail(userEmail);
        return donationRepository.findByDonorIdOrderByCreatedAtDesc(donor.getId())
                .stream()
                .map(this::mapToDonationDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public DonationDto createDonation(CreateDonationRequest request, String userEmail) {
        User donor = getUserByEmail(userEmail);

        Category category = categoryRepository.findById(request.getCategoryId())
                .orElseThrow(() -> new BusinessException("Catégorie inexistante."));

        Donation donation = Donation.builder()
                .donor(donor)
                .category(category)
                .title(request.getTitle().trim())
                .description(request.getDescription().trim())
                .condition(request.getCondition())
                .status(DonationStatus.AVAILABLE)
                .city(request.getCity() != null ? request.getCity() : donor.getCity())
                .neighborhood(request.getNeighborhood() != null ? request.getNeighborhood() : donor.getNeighborhood())
                .quantity(request.getQuantity() != null && request.getQuantity() > 0 ? request.getQuantity() : 1)
                .images(new ArrayList<>())
                .build();

        donation = donationRepository.save(donation);
        return mapToDonationDto(donation);
    }

    @Transactional
    public DonationDto updateStatus(Long donationId, DonationStatus newStatus, String userEmail) {
        Donation donation = getDonationAndVerifyOwnership(donationId, userEmail);
        donation.setStatus(newStatus);
        donation = donationRepository.save(donation);

        if (newStatus == DonationStatus.GIVEN) {
            requestRepository.findByDonationIdAndStatus(donationId, RequestStatus.PRIORITY)
                    .ifPresent(priorityReq -> {
                        priorityReq.setStatus(RequestStatus.COMPLETED);
                        requestRepository.save(priorityReq);
                    });
        }

        return mapToDonationDto(donation);
    }

    private Donation getDonationAndVerifyOwnership(Long donationId, String userEmail) {
        Donation donation = donationRepository.findById(donationId)
                .orElseThrow(() -> new ResourceNotFoundException("Don introuvable."));

        if (!donation.getDonor().getEmail().equalsIgnoreCase(userEmail)) {
            throw new BusinessException("Seul le donateur propriétaire de l'annonce est autorisé à effectuer cette action.");
        }
        return donation;
    }

    private User getUserByEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable."));
    }

    public DonationDto mapToDonationDto(Donation donation) {
        // On utilise le service dédié pour récupérer les images
        List<String> imageUrls = donationImageService.getImageUrlsForDonation(donation.getId());

        long waitingCount = requestRepository.countByDonationIdAndStatus(donation.getId(), RequestStatus.WAITING)
                + requestRepository.countByDonationIdAndStatus(donation.getId(), RequestStatus.PRIORITY);

        User donor = donation.getDonor();
        UserPublicDto donorPublic = UserPublicDto.builder()
                .id(donor.getId())
                .username(donor.getUsername())
                .firstName(donor.getFirstName())
                .city(donor.getCity())
                .neighborhood(donor.getNeighborhood())
                .age(donor.getAge())
                .bio(donor.getBio())
                .avatarUrl(donor.getAvatarUrl())
                .isVerified(donor.getIsVerified())
                .createdAt(donor.getCreatedAt())
                .build();

        return DonationDto.builder()
                .id(donation.getId())
                .title(donation.getTitle())
                .description(donation.getDescription())
                .condition(donation.getCondition())
                .status(donation.getStatus())
                .city(donation.getCity())
                .neighborhood(donation.getNeighborhood())
                .quantity(donation.getQuantity())
                .categoryId(donation.getCategory().getId())
                .categoryName(donation.getCategory().getName())
                .categorySlug(donation.getCategory().getSlug())
                .donor(donorPublic)
                .imageUrls(imageUrls)
                .waitingRequestsCount((int) waitingCount)
                .createdAt(donation.getCreatedAt())
                .updatedAt(donation.getUpdatedAt())
                .build();
    }
}