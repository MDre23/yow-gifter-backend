package cm.yowgifter.yow_gifter_backend.web.controller;

import cm.yowgifter.yow_gifter_backend.service.ReportService;
import cm.yowgifter.yow_gifter_backend.web.dto.CreateReportRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users/{userId}/reports")
@RequiredArgsConstructor
@Tag(name = "Signalements citoyens", description = "Signalement d'un comportement inapproprié")
public class ReportController {

    private final ReportService reportService;

    @PostMapping
    @Operation(summary = "Signaler un utilisateur (avec motif obligatoire)")
    public ResponseEntity<Void> reportUser(
            @PathVariable Long userId,
            @Valid @RequestBody CreateReportRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        reportService.reportUser(
                userDetails.getUsername(),
                userId,
                request.getReason(),
                request.getDetails(),
                request.getDonationId()
        );
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }
}