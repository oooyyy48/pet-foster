package com.pawneighbors.foster.account.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("foster.bootstrap")
public record AdminBootstrapProperties(String adminPhone, String adminPassword, boolean grantAssistantMessageRead, boolean siteOwner) {
}
