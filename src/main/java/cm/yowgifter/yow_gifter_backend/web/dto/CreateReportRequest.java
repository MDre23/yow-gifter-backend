package cm.yowgifter.yow_gifter_backend.web.dto;

import cm.yowgifter.yow_gifter_backend.domain.enums.ReportReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateReportRequest {

    @NotNull(message = "Le motif du signalement est obligatoire")
    private ReportReason reason;

    @Size(max = 1000, message = "Les détails ne doivent pas dépasser 1000 caractères")
    private String details;

    private Long donationId;
}