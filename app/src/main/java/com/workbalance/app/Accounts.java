package com.workbalance.app;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

import javax.crypto.*;
import javax.crypto.spec.*;

final class Accounts {
    static final String[] DEPTS = {"Software Engineering", "Operations", "People & HR", "Finance"};
    static final String[] MANAGERS = {
        "manager", "operations.manager", "people.manager", "finance.manager"
    };
    static final String DOMAIN = "@workbalance.local";

    static String salt() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        return hex(b);
    }

    static String hex(byte[] data) {
        StringBuilder s = new StringBuilder();
        for (byte b : data) s.append(Integer.toHexString((b & 255) + 256).substring(1));
        return s.toString();
    }

    static String hash(String password, String salt) {
        try {
            PBEKeySpec key =
                    new PBEKeySpec(
                            password.toCharArray(),
                            salt.getBytes(StandardCharsets.UTF_8),
                            60000,
                            256);
            return hex(
                    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
                            .generateSecret(key)
                            .getEncoded());
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }

    static boolean verify(Row row, String password) {
        return !row.isEmpty()
                && MessageDigest.isEqual(
                        hash(password, row.s("salt")).getBytes(StandardCharsets.UTF_8),
                        row.s("digest").getBytes(StandardCharsets.UTF_8));
    }
}
