package cm.yowgifter.yow_gifter_backend.web.dto;

import cm.yowgifter.yow_gifter_backend.domain.enums.DonationCondition;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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
public class CreateDonationRequest {

    @NotNull(message = "La catégorie est obligatoire")
    private Long categoryId;

    @NotBlank(message = "Le titre de l'objet est obligatoire")
    @Size(max = 150, message = "Le titre ne doit pas dépasser 150 caractères")
    private String title;

    @NotBlank(message = "La description est obligatoire")
    @Size(max = 3000, message = "La description ne doit pas dépasser 3000 caractères")
    private String description;

    @NotNull(message = "L'état de l'objet est obligatoire")
    private DonationCondition condition;

    @Size(max = 100, message = "La ville ne doit pas dépasser 100 caractères")
    private String city;

    @NotBlank(message = "Le quartier de remise est obligatoire")
    @Size(max = 150, message = "Le quartier ne doit pas dépasser 150 caractères")
    private String neighborhood;

    @Min(value = 1, message = "La quantité doit être au moins 1")
    @Max(value = 100, message = "La quantité ne peut pas dépasser 100")
    @Builder.Default
    private Integer quantity = 1;
}
