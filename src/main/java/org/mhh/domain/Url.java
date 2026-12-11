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
    @Column(length = 2048, unique = true)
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
}
