package cm.yowgifter.yow_gifter_backend.web.controller;

import cm.yowgifter.yow_gifter_backend.service.AppointmentService;
import cm.yowgifter.yow_gifter_backend.web.dto.AppointmentDto;
import cm.yowgifter.yow_gifter_backend.web.dto.HandoverCodeDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Rendez-vous de remise", description = "Planification, code de remise (QR) et confirmation")
public class AppointmentController {

    private final AppointmentService appointmentService;

    @GetMapping("/appointments")
    @Operation(summary = "Lister tous mes rendez-vous (donateur ou bénéficiaire)")
    public ResponseEntity<List<AppointmentDto>> getMyAppointments(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(appointmentService.getMyAppointments(userDetails.getUsername()));
    }

    @PutMapping("/conversations/{id}/appointment")
    @Operation(summary = "Planifier ou mettre à jour le rendez-vous d'une conversation")
    public ResponseEntity<AppointmentDto> scheduleAppointment(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        Instant scheduledAt = Instant.parse(body.get("scheduledAt"));
        String location = body.get("location");
        return ResponseEntity.ok(
                appointmentService.schedule(id, scheduledAt, location, userDetails.getUsername())
        );
    }

    @GetMapping("/appointments/{id}/handover-code")
    @Operation(summary = "Récupérer le code de remise (à afficher en QR)")
    public ResponseEntity<HandoverCodeDto> getHandoverCode(
            @PathVariable Long id,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        String code = appointmentService.getHandoverCode(id, userDetails.getUsername());
        return ResponseEntity.ok(HandoverCodeDto.builder().code(code).build());
    }

    @PostMapping("/appointments/{id}/confirm")
    @Operation(summary = "Confirmer la remise avec le code de remise")
    public ResponseEntity<AppointmentDto> confirmHandover(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(
                appointmentService.confirmHandover(id, body.get("code"), userDetails.getUsername())
        );
    }
}