package com.securerag.fga;

import com.securerag.authz.PermissionType;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.springframework.core.io.ClassPathResource;

/** The OpenFGA authorization model and the PermissionType ↔ relation mapping. */
public final class FgaModel {

    private FgaModel() {
    }

    public static String json() {
        try (InputStream in = new ClassPathResource("openfga/model.json").getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot load openfga/model.json", e);
        }
    }

    public static String relationFor(PermissionType permission) {
        return switch (permission) {
            case VIEWER -> "viewer";
            case EDITOR -> "editor";
            case OWNER -> "owner";
        };
    }

    public static Optional<PermissionType> permissionFor(String relation) {
        return switch (relation) {
            case "viewer" -> Optional.of(PermissionType.VIEWER);
            case "editor" -> Optional.of(PermissionType.EDITOR);
            case "owner" -> Optional.of(PermissionType.OWNER);
            default -> Optional.empty();
        };
    }
}
