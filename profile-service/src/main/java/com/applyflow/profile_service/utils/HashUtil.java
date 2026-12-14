package com.applyflow.profile_service.utils;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class HashUtil {

    private static final String SHA_256 = "SHA-256";

    private HashUtil() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    public static String sha256(byte[] data) {
        if (data == null) {
            throw new IllegalArgumentException("Input byte array must not be null");
        }
        try {
            MessageDigest digest = MessageDigest.getInstance(SHA_256);
            byte[] hashBytes = digest.digest(data);
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available in JVM", e);
        }
    }
}