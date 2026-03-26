package xyz.imrine.paperloader;

import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;
import org.eclipse.aether.repository.RemoteRepository;
import org.eclipse.aether.repository.RepositoryPolicy;

/**
 * Immutable repository configuration for runtime dependency resolution.
 */
public record RepositorySpec(
    String id,
    String url,
    boolean releases,
    boolean snapshots
) {

    public static final String LOCAL_REPOSITORY_SYSTEM_PROPERTY = "paper.runtime.localRepository";
    public static final String LOCAL_REPOSITORY_ENV = "PAPER_RUNTIME_LOCAL_REPOSITORY";

    /**
     * Fallback Maven Central mirror URL used on Paper versions older than 1.21.11,
     * where {@code MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR} does not exist yet.
     */
    private static final String FALLBACK_MAVEN_CENTRAL_MIRROR = "https://maven-central.storage-download.googleapis.com/maven2";

    public RepositorySpec {
        id = requireToken(id, "id");
        url = normalizeUrl(requireToken(url, "url"));
    }

    public static RepositorySpec of(String id, String url) {
        return new RepositorySpec(id, url, true, true);
    }

    public static RepositorySpec mavenCentralMirror() {
        return new RepositorySpec("central", resolveMavenCentralMirrorUrl(), true, false);
    }

    /**
     * Resolves the Maven Central mirror URL in a version-safe way.
     * <p>
     * {@code MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR} was introduced in Paper 1.21.11.
     * On older Paper builds (1.21.x) this field does not exist, so we use reflection to access it
     * safely and fall back to a hardcoded URL when it is absent.
     */
    private static String resolveMavenCentralMirrorUrl() {
        try {
            Field field = MavenLibraryResolver.class.getField("MAVEN_CENTRAL_DEFAULT_MIRROR");
            return (String) field.get(null);
        } catch (NoSuchFieldException | IllegalAccessException ignored) {
            // Older Paper version — replicate the same resolution logic the field would have used
            String central = System.getenv("PAPER_DEFAULT_CENTRAL_REPOSITORY");
            if (central == null) {
                central = System.getProperty("org.bukkit.plugin.java.LibraryLoader.centralURL");
            }
            return central != null ? central : FALLBACK_MAVEN_CENTRAL_MIRROR;
        }
    }

    public static Optional<RepositorySpec> localMavenRepository() {
        return localRepositoryPath().map(path -> new RepositorySpec("mavenLocal", path.toUri().toString(), true, true));
    }

    public static Optional<Path> localRepositoryPath() {
        String explicitProperty = normalizeOptional(System.getProperty(LOCAL_REPOSITORY_SYSTEM_PROPERTY));
        if (explicitProperty != null) {
            return existingDirectory(Paths.get(explicitProperty));
        }

        String explicitEnvironment = normalizeOptional(System.getenv(LOCAL_REPOSITORY_ENV));
        if (explicitEnvironment != null) {
            return existingDirectory(Paths.get(explicitEnvironment));
        }

        Path userHome = Paths.get(System.getProperty("user.home", ""));
        if (userHome.toString().isBlank()) {
            return Optional.empty();
        }

        return existingDirectory(userHome.resolve(".m2").resolve("repository"));
    }

    public RemoteRepository toRemoteRepository() {
        RepositoryPolicy releasePolicy = new RepositoryPolicy(releases, RepositoryPolicy.UPDATE_POLICY_DAILY, RepositoryPolicy.CHECKSUM_POLICY_FAIL);
        RepositoryPolicy snapshotPolicy = new RepositoryPolicy(snapshots, RepositoryPolicy.UPDATE_POLICY_ALWAYS, RepositoryPolicy.CHECKSUM_POLICY_FAIL);

        return new RemoteRepository.Builder(id, "default", url)
            .setReleasePolicy(releasePolicy)
            .setSnapshotPolicy(snapshotPolicy)
            .build();
    }

    private static Optional<Path> existingDirectory(Path candidate) {
        Path normalized = candidate.toAbsolutePath().normalize();
        return Files.isDirectory(normalized) ? Optional.of(normalized) : Optional.empty();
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

    private static String normalizeUrl(String rawUrl) {
        String normalized = rawUrl.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }
}
