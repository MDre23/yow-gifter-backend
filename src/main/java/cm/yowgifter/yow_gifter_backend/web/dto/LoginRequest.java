package cm.yowgifter.yow_gifter_backend.web.dto;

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
public class LoginRequest {

    @NotBlank(message = "L'identifiant (email ou nom d'utilisateur) est obligatoire")
    @Size(max = 254, message = "L'identifiant est trop long")
    private String email; // On garde le nom "email" pour ne pas casser l'API, mais ça accepte les deux

    @NotBlank(message = "Le mot de passe est obligatoire")
    @Size(max = 128, message = "Le mot de passe ne doit pas dépasser 128 caractères")
    private String password;
}