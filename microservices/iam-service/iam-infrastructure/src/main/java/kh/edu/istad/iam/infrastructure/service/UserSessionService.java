package kh.edu.istad.iam.infrastructure.service;

import jakarta.servlet.http.HttpServletRequest;
import kh.edu.istad.iam.application.port.out.UserSessionPort;
import kh.edu.istad.iam.application.result.UserSessionResult;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class UserSessionService implements UserSessionPort {

    private final Map<String, Map<String, UserSessionResult>> sessionsByOwner = new ConcurrentHashMap<>();

    private String owner() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Authentication required");
        }
        return switch (authentication.getPrincipal()) {
            case Jwt jwt -> {
                if (!(jwt.getClaims().get("preferred_username") instanceof String name) || name.isBlank()) {
                    throw new AccessDeniedException("IAM user required");
                }
                yield ownerKey("iam", jwt.getSubject());
            }
            case OAuth2User user -> ownerKey("iam", user.getAttribute("iam_user_uuid"));
            default -> ownerKey("local", authentication.getName());
        };
    }

    private String ownerKey(String type, String value) {
        if (value == null || value.isBlank()) throw new AccessDeniedException("IAM user required");
        return type + ":" + value;
    }

    @Override
    public List<UserSessionResult> findActiveSessions(String clientIp) {
        return findActiveSessions(clientIp, null, null);
    }

    @Override
    public List<UserSessionResult> findActiveSessions(String clientIp, String userAgent, String currentSessionId) {
        String ip = (clientIp != null && !clientIp.isBlank()) ? clientIp : "127.0.0.1";
        String id = currentSessionId == null ? "sess-current" : currentSessionId;

        String device = parseDevice(userAgent);
        String browser = parseBrowser(userAgent);
        String location = "127.0.0.1".equals(ip) || "0:0:0:0:0:0:0:1".equals(ip)
                ? "Phnom Penh, Cambodia (Local Network)"
                : "Phnom Penh, Cambodia";

        var sessions = sessionsByOwner.computeIfAbsent(owner(), key -> new ConcurrentHashMap<>());
        sessions.put(id, new UserSessionResult(id, device, browser, ip, location, "Just now", true));
        return sessions.values().stream()
                .map(session -> new UserSessionResult(session.id(), session.device(), session.browser(),
                        session.ip(), session.location(), session.lastActive(), id.equals(session.id())))
                .toList();
    }

    @Override
    public void terminateSession(String sessionId) {
        var sessions = sessionsByOwner.get(owner());
        if (sessions != null && sessionId != null) sessions.remove(sessionId);
    }

    @Override
    public void terminateAllOtherSessions(String currentSessionId) {
        var sessions = sessionsByOwner.get(owner());
        if (sessions != null) sessions.keySet().removeIf(id -> !id.equals(currentSessionId));
    }

    private static String parseDevice(String ua) {
        if (ua == null || ua.isBlank()) return "Windows PC";
        if (ua.contains("Windows NT 10.0")) return "Windows 11 / 10 Pro";
        if (ua.contains("Windows")) return "Windows PC";
        if (ua.contains("Macintosh") || ua.contains("Mac OS")) return "macOS Device";
        if (ua.contains("iPhone")) return "iPhone";
        if (ua.contains("iPad")) return "iPad";
        if (ua.contains("Android")) return "Android Device";
        if (ua.contains("Linux")) return "Linux Workstation";
        return "Workstation Device";
    }

    private static String parseBrowser(String ua) {
        if (ua == null || ua.isBlank()) return "Chrome Browser";
        if (ua.contains("Edg/")) return "Microsoft Edge";
        if (ua.contains("Chrome/") && !ua.contains("Edg/")) return "Google Chrome";
        if (ua.contains("Firefox/")) return "Mozilla Firefox";
        if (ua.contains("Safari/") && !ua.contains("Chrome/")) return "Apple Safari";
        return "Web Browser";
    }

    public static String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "127.0.0.1";
        }
        String clientIp = request.getHeader("X-Forwarded-For");
        if (clientIp == null || clientIp.isBlank()) {
            clientIp = request.getHeader("X-Real-IP");
        }
        if (clientIp == null || clientIp.isBlank()) {
            clientIp = request.getRemoteAddr();
        }
        if (clientIp != null && clientIp.contains(",")) {
            clientIp = clientIp.split(",")[0].trim();
        }
        if (clientIp == null || clientIp.equals("0:0:0:0:0:0:0:1")) {
            clientIp = "127.0.0.1";
        }
        return clientIp;
    }
}
