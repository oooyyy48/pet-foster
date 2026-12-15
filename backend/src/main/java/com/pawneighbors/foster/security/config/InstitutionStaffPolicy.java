package com.pawneighbors.foster.security.config;

import java.util.Set;
import java.util.regex.Pattern;

/** The employee surface is opt-in, including shared endpoints outside /institution. */
public final class InstitutionStaffPolicy {
    private static final Set<String> IDENTITY = Set.of("/api/v1/me", "/api/v1/institution/me");
    private static final Set<String> READ = Set.of("/api/v1/institution/dashboard/fulfillment",
            "/api/v1/institution/orders");
    private static final Pattern READ_RESOURCE = Pattern.compile(
            "/api/v1/(?:institution/orders/[0-9]+(?:/health-records)?|order-conversations/[0-9]+/messages"
                    + "|media/[0-9]+)");
    private static final Pattern WRITE_RESOURCE = Pattern.compile(
            "/api/v1/(?:institution/orders/[0-9]+/(?:accept|reject|check-in|check-out|health-records)"
                    + "|order-conversations/[0-9]+/messages|media)");

    private InstitutionStaffPolicy() {}

    public static boolean allows(String method, String path, boolean mustChangePassword) {
        if (method.equals("GET") && IDENTITY.contains(path)) return true;
        if (method.equals("POST") && path.equals("/api/v1/me/password")) return true;
        if (mustChangePassword) return false;
        if (method.equals("GET") && path.matches("/api/v1/(?:notifications(?:/unread-count)?|messages/unread-count|chat/(?:conversations(?:/[0-9]+/channels)?|channels/[0-9]+/messages|search))")) return true;
        if (method.equals("POST") && path.matches("/api/v1/chat/(?:conversations|channels/[0-9]+/messages|messages/[0-9]+/recall)")) return true;
        if (method.equals("PATCH") && path.matches("/api/v1/(?:notifications/(?:read-all|[0-9]+/read)|chat/channels/[0-9]+/read)")) return true;
        return switch (method) {
            case "GET" -> READ.contains(path) || READ_RESOURCE.matcher(path).matches();
            case "POST" -> WRITE_RESOURCE.matcher(path).matches();
            default -> false;
        };
    }
}
