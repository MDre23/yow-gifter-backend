package cm.yowgifter.yow_gifter_backend.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RegisterRequest {

    @NotBlank(message = "L'email est obligatoire")
    @Email(message = "Format d'email invalide")
    @Size(max = 254, message = "L'email ne doit pas dépasser 254 caractères")
    private String email;

    @NotBlank(message = "Le mot de passe est obligatoire")
    @Size(min = 6, max = 128, message = "Le mot de passe doit comporter entre 6 et 128 caractères")
    private String password;

    @NotBlank(message = "Le pseudo est obligatoire")
    private String username;

    @NotBlank(message = "Le prénom est obligatoire")
    private String firstName;

    @NotBlank(message = "Le nom de famille est obligatoire")
    private String lastName;

    private String phone;

    private String city;

    @NotBlank(message = "Le quartier est obligatoire")
    private String neighborhood;

    private Integer age;

    private String bio;
}
