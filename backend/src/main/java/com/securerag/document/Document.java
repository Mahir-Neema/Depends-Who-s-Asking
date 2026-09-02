package com.securerag.document;

public record Document(String id, String name, String ownerId, String tenantId,
                       String storagePath, String status) {
}
