package org.mhh.domain;

import jakarta.persistence.*;
import lombok.Getter;

@Entity
@Getter
public class OwnerWorkspace {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String keyHash;

    @Column(unique = true, length = 64)
    private String analyticsKeyHash;

    protected OwnerWorkspace() {}

    public OwnerWorkspace(String keyHash) {
        this.keyHash = keyHash;
    }

    public void rotate(String hash) {
        this.keyHash = hash;
        revokeAnalyticsKey();
    }

    public void rotateAnalyticsKey(String hash) {
        analyticsKeyHash = hash;
    }

    public void revokeAnalyticsKey() {
        analyticsKeyHash = null;
    }
}
