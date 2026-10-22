package sv.timdev.dto;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class AccountProfileForm {
    @NotBlank @Size(max=100) @Pattern(regexp="[\\p{L}\\p{M}\\p{N}_.@-]+",message="Use letters, numbers, dots, underscores, @ or hyphens.")
    private String username;
    @Size(max=100) private String firstName;
    @Size(max=100) private String lastName;
    @Email @Size(max=200) private String email;
    @Size(max=40) private String phoneNumber;
    @Size(max=200) private String currentPassword;
    @Size(max=72) private String newPassword;
    @Size(max=72) private String confirmPassword;
}
