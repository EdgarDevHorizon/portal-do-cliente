package br.com.qwerty.portal.deliverable;

import java.util.Set;

public enum MediaKind {
    VIDEO(Set.of("video/mp4", "video/quicktime", "video/webm")),
    IMAGE(Set.of("image/png", "image/jpeg", "image/webp")),
    PDF(Set.of("application/pdf"));

    private final Set<String> mimeTypes;

    MediaKind(Set<String> mimeTypes) {
        this.mimeTypes = mimeTypes;
    }

    public boolean accepts(String mimeType) {
        return mimeType != null && mimeTypes.contains(mimeType);
    }

    public Set<String> mimeTypes() {
        return mimeTypes;
    }
}
