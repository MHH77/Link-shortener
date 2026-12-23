package org.mhh.service;

import java.util.Locale;

public record Visitor(String os, String device, String browser) {
    public static Visitor parse(String agent) {
        String value = agent == null ? "" : agent.toLowerCase(Locale.ROOT);
        String os = value.contains("android") ? "Android"
                : value.contains("iphone") || value.contains("ipad") || value.contains("ipod")
                  || value.contains("macintosh") && value.contains("mobile") ? "iOS"
                : value.contains("windows") ? "Windows" : value.contains("mac") ? "macOS"
                : value.contains("linux") || value.contains("x11") ? "Linux" : "Other";
        String device = switch (os) {
            case "iOS", "Android" -> "Mobile";
            case "Other" -> "Other";
            default -> "Desktop";
        };
        String browser = value.contains("edg/") ? "Edge" : value.contains("opr/") ? "Opera"
                : value.contains("firefox") || value.contains("fxios") ? "Firefox"
                : value.contains("chrome") || value.contains("crios") ? "Chrome"
                : value.contains("safari") ? "Safari" : "Other";
        return new Visitor(os, device, browser);
    }
}
