package sv.timdev.config;

import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.rememberme.TokenBasedRememberMeServices;
import sv.timdev.repository.UserRepository;

/** Bind remember-me cookies to the permission revision at the time of sign-in. */
public class PermissionRememberMeServices extends TokenBasedRememberMeServices {
    private final UserRepository users;

    public PermissionRememberMeServices(String key, UserDetailsService details, UserRepository users) {
        super(key, details);
        this.users = users;
        setTokenValiditySeconds(Integer.MAX_VALUE);
        setParameter("remember-me");
    }

    @Override
    protected String makeTokenSignature(long expiry, String username, String password, RememberMeTokenAlgorithm algorithm) {
        long revision = users.findPermissionVersionByUsername(username).orElse(-1L);
        return super.makeTokenSignature(expiry, username, (revision == 0 ? password : password + ":permission-version:" + revision), algorithm);
    }
}
