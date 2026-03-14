package com.fss.core;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class Security {
    public enum Role { ADMIN, GUEST }
    
    public static class Session {
        public String ip;
        public Role role;
        public Session(String ip, Role role) { this.ip = ip; this.role = role; }
    }

    // Stores tokens mapped to sessions
    private static final ConcurrentHashMap<String, Session> activeSessions = new ConcurrentHashMap<>();

    // Returns a token + role object or null
    public static String[] authenticate(String password, String ip) {
        Role role = null;
        if (Config.ADMIN_PASSWORD.equals(password)) role = Role.ADMIN;
        else if (Config.GUEST_PASSWORD.equals(password)) role = Role.GUEST;
        
        if (role != null) {
            String token = UUID.randomUUID().toString();
            activeSessions.put(token, new Session(ip, role));
            return new String[]{ token, role.name() };
        }
        return null;
    }

    public static boolean validateToken(String token, String ip) {
        if (token == null) return false;
        Session session = activeSessions.get(token);
        return session != null && session.ip.equals(ip);
    }
    
    public static boolean isAdmin(String token) {
        if (token == null) return false;
        Session session = activeSessions.get(token);
        return session != null && session.role == Role.ADMIN;
    }

    public static void clearTokens() {
        activeSessions.clear();
    }
}
