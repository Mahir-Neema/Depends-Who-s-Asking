package com.securerag.authz;

public enum PermissionType {
    VIEWER(1), EDITOR(2), OWNER(3);

    private final int rank;

    PermissionType(int rank) {
        this.rank = rank;
    }

    public boolean atLeast(PermissionType other) {
        return this.rank >= other.rank;
    }
}
