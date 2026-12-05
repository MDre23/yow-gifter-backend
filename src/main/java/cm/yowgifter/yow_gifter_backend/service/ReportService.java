package cm.yowgifter.yow_gifter_backend.service;

import cm.yowgifter.yow_gifter_backend.domain.Donation;
import cm.yowgifter.yow_gifter_backend.domain.Report;
import cm.yowgifter.yow_gifter_backend.domain.User;
import cm.yowgifter.yow_gifter_backend.domain.enums.ReportReason;
import cm.yowgifter.yow_gifter_backend.repository.DonationRepository;
import cm.yowgifter.yow_gifter_backend.repository.ReportRepository;
import cm.yowgifter.yow_gifter_backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final ReportRepository reportRepository;
    private final UserRepository userRepository;
    private final DonationRepository donationRepository;

    @Transactional
    public void reportUser(String reporterEmail, Long reportedUserId, ReportReason reason,
                           String details, Long donationId) {
        if (reason == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le motif du signalement est obligatoire.");
        }

        User reporter = userRepository.findByEmail(reporterEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable."));

        if (reporter.getId().equals(reportedUserId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vous ne pouvez pas vous signaler vous-même.");
        }

        User reportedUser = userRepository.findById(reportedUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur signalé introuvable."));

        Donation donation = null;
        if (donationId != null) {
            donation = donationRepository.findById(donationId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Don introuvable."));
        }

        Report report = Report.builder()
                .reporter(reporter)
                .reportedUser(reportedUser)
                .donation(donation)
                .reason(reason)
                .details(details != null ? details.trim() : null)
                .status("OPEN")
                .build();

        reportRepository.save(report);
    }
}