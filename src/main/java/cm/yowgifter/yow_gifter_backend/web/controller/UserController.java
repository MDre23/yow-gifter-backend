package cm.yowgifter.yow_gifter_backend.web.controller;

import cm.yowgifter.yow_gifter_backend.domain.User;
import cm.yowgifter.yow_gifter_backend.repository.UserRepository;
import cm.yowgifter.yow_gifter_backend.service.AuthService;
import cm.yowgifter.yow_gifter_backend.web.dto.UserDto;
import cm.yowgifter.yow_gifter_backend.web.dto.UserPublicDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@Tag(name = "Utilisateurs", description = "Gestion du profil personnel et consultation publique protégée")
public class UserController {

    private final AuthService authService;
    private final UserRepository userRepository;

    @GetMapping("/me")
    @Operation(summary = "Consulter son profil privé complet")
    public ResponseEntity<UserDto> getMyProfile(@AuthenticationPrincipal UserDetails userDetails) {
        return ResponseEntity.ok(authService.getCurrentUser(userDetails.getUsername()));
    }

    @PutMapping("/me")
    @Operation(summary = "Mettre à jour ses informations de profil")
    public ResponseEntity<UserDto> updateMyProfile(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestBody UserDto updateDto
    ) {
        return ResponseEntity.ok(authService.updateProfile(userDetails.getUsername(), updateDto));
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Mettre à jour l'avatar de l'utilisateur")
    public ResponseEntity<UserDto> uploadAvatar(
            @AuthenticationPrincipal UserDetails userDetails,
            @RequestParam("file") MultipartFile file
    ) {
        return ResponseEntity.ok(authService.uploadAvatar(userDetails.getUsername(), file));
    }

    @GetMapping("/{id}/public")
    @Operation(summary = "Consulter le profil public d'un membre")
    public ResponseEntity<UserPublicDto> getPublicProfile(@PathVariable Long id) {
        return ResponseEntity.ok(authService.getPublicUser(id));
    }

    // NOUVELLE ROUTE : Sert l'image depuis la base de données
    @GetMapping(value = "/{id}/avatar")
    @Operation(summary = "Récupérer l'image de l'avatar d'un utilisateur")
    public ResponseEntity<byte[]> getAvatar(@PathVariable Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable."));

        if (user.getAvatarData() == null || user.getAvatarData().length == 0) {
            return ResponseEntity.notFound().build();
        }

        MediaType mediaType = MediaType.IMAGE_JPEG;
        if (user.getAvatarContentType() != null && !user.getAvatarContentType().isBlank()) {
            mediaType = MediaType.parseMediaType(user.getAvatarContentType());
        }

        return ResponseEntity.ok()
                .contentType(mediaType)
                .body(user.getAvatarData());
    }
}