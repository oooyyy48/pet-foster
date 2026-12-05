package com.pawneighbors.foster.account.model;

import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

public final class AccountCredentials {
    private static final Pattern MOBILE = Pattern.compile("(?:\\+86|0086)?(1[3-9][0-9]{9})");

    private AccountCredentials() {
    }

    public static String normalizePhone(String input, ErrorCode error) {
        String phone = phoneIfValid(input);
        if (phone == null) {
            throw new BusinessException(error);
        }
        return phone;
    }

    public static String phoneIfValid(String input) {
        if (input == null) return null;
        var match = MOBILE.matcher(input.strip());
        return match.matches() ? match.group(1) : null;
    }

    public static void checkPassword(String password, int minimumLength, ErrorCode error) {
        if (password.isBlank() || password.codePointCount(0, password.length()) < minimumLength
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BusinessException(error);
        }
    }

}
