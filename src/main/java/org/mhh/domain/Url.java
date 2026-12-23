package org.mhh.domain;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.ZonedDateTime;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "url")
public class Url {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(length = 2048)
    private String originalUrl;
    @Column(name = "expiration_date")
    private ZonedDateTime expirationDate;
    private long clickCount;
    @Column(length = 64)
    private String managementTokenHash;
    @Enumerated(EnumType.STRING)
    private ModerationState moderationState;
    @Column(unique = true)
    private String shortCode;
    private Long workspaceId;
    private java.util.UUID ownerId;
    private java.time.Instant activeFrom;
    private Long maxClicks;
    @lombok.ToString.Exclude
    private String passwordHash;
    private String iosUrl;
    private String androidUrl;
    private String desktopUrl;
    private String fallbackUrl;
    private boolean enabled = true;
}
