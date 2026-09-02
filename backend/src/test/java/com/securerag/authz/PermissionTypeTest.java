package com.securerag.authz;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionTypeTest {

    @Test
    void hierarchyIsViewerEditorOwner() {
        assertTrue(PermissionType.OWNER.atLeast(PermissionType.VIEWER));
        assertTrue(PermissionType.OWNER.atLeast(PermissionType.EDITOR));
        assertTrue(PermissionType.EDITOR.atLeast(PermissionType.VIEWER));
        assertTrue(PermissionType.VIEWER.atLeast(PermissionType.VIEWER));
        assertFalse(PermissionType.VIEWER.atLeast(PermissionType.EDITOR));
        assertFalse(PermissionType.EDITOR.atLeast(PermissionType.OWNER));
    }
}
