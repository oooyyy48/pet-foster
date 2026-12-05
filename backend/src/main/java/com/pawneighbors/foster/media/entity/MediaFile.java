package com.pawneighbors.foster.media.entity;

public record MediaFile(long id, String relativePath, String mimeType, long sizeBytes, String purpose, long uploadedBy) {
}
