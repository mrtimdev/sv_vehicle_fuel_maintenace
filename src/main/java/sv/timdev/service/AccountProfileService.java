package sv.timdev.service;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.BindingResult;
import sv.timdev.dto.AccountProfileForm;
import sv.timdev.entity.User;
import sv.timdev.repository.UserRepository;

@Service @RequiredArgsConstructor
public class AccountProfileService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final ApplicationEventPublisher events;
    public AccountProfileForm form(Long id) {
        var u=find(id);var f=new AccountProfileForm();f.setUsername(u.getUsername());f.setEmail(u.getEmail());f.setFirstName(u.getFirstName());f.setLastName(u.getLastName());f.setPhoneNumber(u.getPhoneNumber());return f;
    }
    public User find(Long id) { return users.findById(id).orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED)); }
    private String optional(String value) { return value==null || value.isBlank() ? null : value.trim(); }
    @Transactional
    public boolean update(Long userId,AccountProfileForm form,BindingResult errors) {
        var user=users.lockForPermissionUpdate(userId).orElseThrow();
        boolean usernameChanged=!Objects.equals(user.getUsername(),form.getUsername());
        boolean passwordChanged=form.getNewPassword()!=null && !form.getNewPassword().isBlank();
        String email=optional(form.getEmail());
        boolean emailChanged=!Objects.equals(user.getEmail(),email);
        if(usernameChanged || emailChanged || passwordChanged) {
            if(form.getCurrentPassword()==null || !encoder.matches(form.getCurrentPassword(),user.getPassword())) errors.rejectValue("currentPassword","accountPassword","Enter your current password to change your username, email or password.");
        }
        users.findByUsername(form.getUsername()).filter(other -> !other.getId().equals(userId)).ifPresent(other -> errors.rejectValue("username","accountUsername","This username is already in use."));
        if(email!=null) users.findByEmail(email).filter(other -> !other.getId().equals(userId)).ifPresent(other -> errors.rejectValue("email","accountEmail","This email address is already in use."));
        if(passwordChanged) {
            if(form.getNewPassword().length()<8 || form.getNewPassword().getBytes(StandardCharsets.UTF_8).length>72) errors.rejectValue("newPassword","accountPasswordLength","Use at least 8 characters and no more than 72 UTF-8 bytes.");
            if(!Objects.equals(form.getNewPassword(),form.getConfirmPassword())) errors.rejectValue("confirmPassword","accountPasswordMatch","The passwords do not match.");
        } else if(form.getConfirmPassword()!=null && !form.getConfirmPassword().isBlank()) errors.rejectValue("newPassword","accountPasswordMissing","Enter the new password or clear its confirmation.");
        if(errors.hasErrors()) return false;
        user.setUsername(form.getUsername());user.setFirstName(optional(form.getFirstName()));user.setLastName(optional(form.getLastName()));user.setEmail(email);user.setPhoneNumber(optional(form.getPhoneNumber()));
        if(passwordChanged) user.setPassword(encoder.encode(form.getNewPassword()));
        boolean credentialsChanged=usernameChanged || emailChanged || passwordChanged;
        if(credentialsChanged) user.setPermissionVersion(Math.incrementExact(user.getPermissionVersion()));
        users.saveAndFlush(user);
        if(credentialsChanged) events.publishEvent(new UserPermissionsChanged(userId));
        return credentialsChanged;
    }
}
