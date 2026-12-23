package org.mhh.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
public class FeatureController {
    public record Feature(String key, String title, String description, boolean registeredOnly,
                          String badge, List<String> constraints) {}

    @GetMapping("/api/v1/features")
    public List<Feature> features() {
        return List.of(
                new Feature("originalUrl", "Shorten a URL", "Create a shareable short link.", false,
                        "Free", List.of("HTTP or HTTPS", "2048 characters maximum")),
                new Feature("alias", "Custom alias", "Choose a permanent @code.", false,
                        "Free", List.of("[a-z0-9][a-z0-9-]{2,39}")),
                member("deviceRouting", "Device routing", "Send visitors to the right app or website.",
                        "iosUrl, androidUrl, desktopUrl", "Defaults to originalUrl"),
                member("maxClicks", "Click limit", "Burn the link after a set number of visits.", "Positive integer"),
                member("activeFrom", "Scheduled launch", "Lock the link until launch.", "ISO 8601 with offset"),
                member("expiresAt", "Expiration", "Stop primary redirects at a deadline.", "Future timestamp after launch"),
                member("fallbackUrl", "Fallback", "Route expired or unavailable targets to a backup.", "HTTP or HTTPS"),
                member("password", "Password or PIN", "Require verification for each visit.", "4 to 72 UTF-8 bytes"),
                member("hotSwap", "Edit destination", "Change the target without changing the code.", "Owner only"));
    }

    private Feature member(String key, String title, String description, String... constraints) {
        return new Feature(key, title, description, true, "Members", List.of(constraints));
    }
}
