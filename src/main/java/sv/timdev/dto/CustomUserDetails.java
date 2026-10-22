package sv.timdev.dto;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import sv.timdev.entity.User;

public class CustomUserDetails implements UserDetails {

    private final User user;
    private final long permissionVersion;

    public long getPermissionVersion() { return permissionVersion; }

    public CustomUserDetails(User user) {
        this.user = user;
        this.permissionVersion = user.getPermissionVersion();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // return Collections.singletonList(new SimpleGrantedAuthority("ROLE_" +user.getRole().toString()));
        List<GrantedAuthority> authorities = new ArrayList<>();

        // ROLE
        if (user.getRole()!=null) authorities.add(new SimpleGrantedAuthority("ROLE_" + user.getRole().toString()));

        // PERMISSIONS
        user.getPermissions().forEach(p ->
                authorities.add(new SimpleGrantedAuthority(p.getName()))
        );

        return authorities;
    }

    @Override
    public String getPassword() {
        return user.getPassword();
    }

    @Override
    public String getUsername() {
        return user.getUsername();
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return user.isActive();
    }

    public User getUser() {
        return user;
    }
}
