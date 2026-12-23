package sv.timdev.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TruckQuickLinks {
    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;

    public TruckQuickLinks(@Value("${fuel.quick-view-key:}") String hex) {
        if (!hex.isBlank() && !hex.matches("[0-9a-fA-F]{64}"))
            throw new IllegalArgumentException("FUEL_QUICK_VIEW_KEY must contain 64 hex digits");
        key = hex.isBlank() ? null : new SecretKeySpec(HexFormat.of().parseHex(hex), "AES");
    }

    static String publicBase(String publicUrl) {
        // Telegram rejects single-label hosts in HTML links, including localhost.
        return publicUrl.strip().replaceAll("/+$", "")
                .replaceFirst("(?i)^(?<scheme>https?://)localhost(?=[:/]|$)", "${scheme}127.0.0.1");
    }

    public boolean configured() { return key != null; }

    private String prefix(boolean small) {
        return small ? "/company-small-trucks/" : "/company-trucks/";
    }

    private Cipher cipher(int mode, boolean small, byte[] nonce) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(128, nonce));
        cipher.updateAAD(prefix(small).getBytes(StandardCharsets.US_ASCII));
        return cipher;
    }

    public String path(boolean small, long id) {
        if (!configured()) throw new IllegalStateException("Missing FUEL_QUICK_VIEW_KEY");
        byte[] nonce = new byte[12];
        random.nextBytes(nonce);
        try {
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, small, nonce)
                    .doFinal(ByteBuffer.allocate(Long.BYTES).putLong(id).array());
            byte[] payload = ByteBuffer.allocate(nonce.length + encrypted.length).put(nonce).put(encrypted).array();
            return prefix(small) + Base64.getUrlEncoder().withoutPadding().encodeToString(payload) + "/details?quickView=true";
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot encrypt truck link", e);
        }
    }

    public long decode(boolean small, String token) {
        // 12-byte nonce, 8-byte encrypted ID and 16-byte authentication tag.
        if (!configured() || !token.matches("[A-Za-z0-9_-]{48}"))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        byte[] payload = Base64.getUrlDecoder().decode(token);
        byte[] nonce = java.util.Arrays.copyOf(payload, 12);
        try {
            byte[] plain = cipher(Cipher.DECRYPT_MODE, small, nonce).doFinal(payload, 12, payload.length - 12);
            return ByteBuffer.wrap(plain).getLong();
        } catch (GeneralSecurityException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }
}
