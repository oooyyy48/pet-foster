package com.pawneighbors.foster.account.dto.response;

public record LoginResponse(String accessToken, String tokenType, long expiresIn, AccountResponse account) {
}
