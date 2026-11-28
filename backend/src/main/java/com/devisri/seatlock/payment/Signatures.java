package com.devisri.seatlock.payment;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** HMAC-SHA256 as Razorpay uses it: lower-case hex, compared in constant time. */
public final class Signatures {

    private Signatures() {
    }

    public static String hmacSha256Hex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    /**
     * True if {@code signature} is the HMAC of {@code data}. MessageDigest.isEqual takes the same time however many
     * characters match, so an attacker can't find a valid signature by timing the answers.
     */
    public static boolean matches(String data, String secret, String signature) {
        if (signature == null || secret == null || secret.isBlank()) {
            return false;
        }
        byte[] expected = hmacSha256Hex(data, secret).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, signature.strip().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }
}
