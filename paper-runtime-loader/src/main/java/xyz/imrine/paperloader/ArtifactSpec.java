package xyz.imrine.paperloader;

import java.util.Objects;
import org.eclipse.aether.artifact.DefaultArtifact;

/**
 * Immutable Maven artifact description used by the runtime loader.
 */
public record ArtifactSpec(
    String groupId,
    String artifactId,
    String version,
    String classifier,
    String extension
) {

    private static final String DEFAULT_EXTENSION = "jar";

    public ArtifactSpec {
        groupId = requireToken(groupId, "groupId");
        artifactId = requireToken(artifactId, "artifactId");
        version = requireToken(version, "version");
        classifier = normalizeOptional(classifier);
        extension = normalizeOptional(extension);
        if (extension == null) {
            extension = DEFAULT_EXTENSION;
        }
    }

    public static ArtifactSpec of(String groupId, String artifactId, String version) {
        return new ArtifactSpec(groupId, artifactId, version, null, DEFAULT_EXTENSION);
    }

    public static ArtifactSpec parse(String notation) {
        Objects.requireNonNull(notation, "notation");

        String trimmed = notation.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Artifact notation must not be blank");
        }

        String extension = DEFAULT_EXTENSION;
        String mainPart = trimmed;

        int extensionSeparator = trimmed.indexOf('@');
        if (extensionSeparator >= 0) {
            mainPart = trimmed.substring(0, extensionSeparator);
            extension = requireToken(trimmed.substring(extensionSeparator + 1), "extension");
        }

        String[] parts = mainPart.split(":");
        if (parts.length < 3 || parts.length > 4) {
            throw new IllegalArgumentException("Artifact notation must be groupId:artifactId:version[:classifier][@extension]: " + notation);
        }

        String classifier = parts.length == 4 ? parts[3] : null;
        return new ArtifactSpec(parts[0], parts[1], parts[2], classifier, extension);
    }

    public DefaultArtifact toDefaultArtifact() {
        return new DefaultArtifact(groupId, artifactId, classifier, extension, version);
    }

    public String gav() {
        return groupId + ":" + artifactId + ":" + version;
    }

    public String notation() {
        StringBuilder builder = new StringBuilder(gav());
        if (classifier != null) {
            builder.append(':').append(classifier);
        }
        if (!DEFAULT_EXTENSION.equals(extension)) {
            builder.append('@').append(extension);
        }
        return builder.toString();
    }

    private static String requireToken(String value, String label) {
        String normalized = normalizeOptional(value);
        if (normalized == null) {
            throw new IllegalArgumentException(label + " must not be blank");
        }
        return normalized;
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }
}

