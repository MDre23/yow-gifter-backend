package cm.yowgifter.yow_gifter_backend.web.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AppointmentDto {
    private Long id;
    private Long conversationId;
    private Long donationId;
    private String donationTitle;
    private String donationImageUrl;
    private String donationStatus;
    private Instant scheduledAt;
    private String location;
    private String status; // SCHEDULED | COMPLETED | CANCELLED
    private String role;   // DONOR | BENEFICIARY
    private UserPublicDto counterpart;
    private Instant completedAt;
}