package org.mhh.domain;

import jakarta.persistence.*;
import lombok.Getter;

@Entity
@Getter
public class OwnerWorkspace {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private java.util.UUID ownerId;

    @Column(nullable = false, length = 80)
    private String name = "Workspace";

    @Column(unique = true, length = 64)
    private String keyHash;

    @Column(unique = true, length = 64)
    private String analyticsKeyHash;

    protected OwnerWorkspace() {}

    public void claim(java.util.UUID owner) {
        if (ownerId != null) throw new org.mhh.auth.ApiFailure(409, "WORKSPACE_ALREADY_CLAIMED");
        ownerId = java.util.Objects.requireNonNull(owner);
    }

    public void rename(String value) { name = value.strip(); }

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
