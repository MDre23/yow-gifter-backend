package cm.yowgifter.yow_gifter_backend.service;

import cm.yowgifter.yow_gifter_backend.domain.User;
import cm.yowgifter.yow_gifter_backend.repository.UserRepository;
import cm.yowgifter.yow_gifter_backend.security.JwtService;
import cm.yowgifter.yow_gifter_backend.web.dto.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.io.InputStream;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Un compte existe déjà avec cette adresse email.");
        }
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce pseudonyme est déjà utilisé.");
        }

        String finalFirstName = (request.getFirstName() != null && !request.getFirstName().trim().isEmpty()) 
                                ? request.getFirstName().trim() 
                                : request.getUsername().trim();
        String finalLastName = (request.getLastName() != null) ? request.getLastName().trim() : "";

        User user = User.builder()
                .email(request.getEmail().trim().toLowerCase())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .username(request.getUsername().trim())
                .firstName(finalFirstName)
                .lastName(finalLastName)
                .phone(request.getPhone())
                .city(request.getCity() != null ? request.getCity() : "Yaoundé")
                .neighborhood(request.getNeighborhood())
                .age(request.getAge())
                .bio(request.getBio())
                .isVerified(false)
                .build();

        user = userRepository.save(user);
        UserDetails userDetails = userDetailsService.loadUserByUsername(user.getEmail());
        String token = jwtService.generateToken(userDetails);

        return AuthResponse.builder().token(token).user(mapToUserDto(user)).build();
    }

    public AuthResponse login(LoginRequest request) {
        String identifier = request.getEmail().trim();
        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(identifier, request.getPassword()));
        } catch (AuthenticationException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Identifiants incorrects.");
        }

        User user = userRepository.findByEmail(identifier.toLowerCase())
                .or(() -> userRepository.findByUsername(identifier))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable."));

        UserDetails userDetails = userDetailsService.loadUserByUsername(user.getEmail());
        String token = jwtService.generateToken(userDetails);

        return AuthResponse.builder().token(token).user(mapToUserDto(user)).build();
    }

    public UserDto getCurrentUser(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable."));
        return mapToUserDto(user);
    }

    @Transactional
    public UserDto updateProfile(String email, UserDto updateDto) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable."));

        if (updateDto.getUsername() != null && !updateDto.getUsername().trim().isEmpty()) {
            String newUsername = updateDto.getUsername().trim();
            if (!newUsername.equals(user.getUsername())) {
                if (userRepository.existsByUsername(newUsername)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Ce nom d'utilisateur est déjà utilisé.");
                }
                user.setUsername(newUsername);
            }
        }

        if (updateDto.getFirstName() != null) user.setFirstName(updateDto.getFirstName().trim());
        if (updateDto.getLastName() != null) user.setLastName(updateDto.getLastName().trim());
        if (updateDto.getNeighborhood() != null) user.setNeighborhood(updateDto.getNeighborhood().trim());
        if (updateDto.getAge() != null) user.setAge(updateDto.getAge());
        if (updateDto.getBio() != null) user.setBio(updateDto.getBio().trim());
        
        user = userRepository.save(user);
        return mapToUserDto(user);
    }

    @Transactional
    public UserDto uploadAvatar(String email, MultipartFile file) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Utilisateur introuvable."));
        
        // 1. Vérification de la taille (max 2 Mo)
        if (file.getSize() > 2 * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "L'image de profil est trop lourde (max 2 Mo).");
        }

        // 2. Vérification du Content-Type
        String contentType = file.getContentType();
        if (contentType == null || 
            (!contentType.equals("image/jpeg") && 
             !contentType.equals("image/png") && 
             !contentType.equals("image/webp"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Format non supporté. Utilisez JPG, PNG ou WEBP.");
        }

        // 3. VÉRIFICATION CRUCIALE : Est-ce une vraie image ? (Anti-Webshell)
        try (InputStream is = file.getInputStream()) {
            if (ImageIO.read(is) == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le fichier fourni n'est pas une image valide.");
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Impossible de lire le fichier.");
        }

        try {
            user.setAvatarData(file.getBytes());
            user.setAvatarContentType(contentType);
            user.setAvatarUrl("/api/v1/users/" + user.getId() + "/avatar");
            user = userRepository.save(user);
            return mapToUserDto(user);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Erreur lors de la sauvegarde de l'image.");
        }
    }

    public UserPublicDto getPublicUser(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Profil citoyen introuvable."));

        return UserPublicDto.builder()
                .id(user.getId()).username(user.getUsername()).firstName(user.getFirstName())
                .city(user.getCity()).neighborhood(user.getNeighborhood()).age(user.getAge())
                .bio(user.getBio()).avatarUrl(user.getAvatarUrl()).isVerified(user.getIsVerified())
                .createdAt(user.getCreatedAt()).build();
    }

    public UserDto mapToUserDto(User user) {
        return UserDto.builder()
                .id(user.getId()).email(user.getEmail()).username(user.getUsername())
                .firstName(user.getFirstName()).lastName(user.getLastName()).phone(user.getPhone())
                .city(user.getCity()).neighborhood(user.getNeighborhood()).age(user.getAge())
                .bio(user.getBio()).avatarUrl(user.getAvatarUrl()).isVerified(user.getIsVerified())
                .createdAt(user.getCreatedAt()).build();
    }
}