package xyz.imrine.paperloader;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.library.impl.JarLibrary;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import org.eclipse.aether.graph.Dependency;

/**
 * Entry point for configuring runtime Maven dependencies in a Paper PluginLoader.
 */
public final class PaperRuntimeLibraries {

    private PaperRuntimeLibraries() {
    }

    public static Builder builder() {
        return new Builder();
    }

    public static void configure(PluginClasspathBuilder classpathBuilder, Consumer<Builder> customizer) {
        Objects.requireNonNull(customizer, "customizer");
        Builder builder = builder();
        customizer.accept(builder);
        builder.register(classpathBuilder);
    }

    public static final class Builder {

        private final LinkedHashSet<ArtifactSpec> artifacts = new LinkedHashSet<>();
        private final LinkedHashMap<String, RepositorySpec> repositoriesByUrl = new LinkedHashMap<>();
        private Path localRepositoryOverride;
        private boolean includeLocalRepository = true;
        private boolean includeMavenCentral = true;
        private static final Duration CENTRAL_PROBE_TIMEOUT = Duration.ofSeconds(3);
        private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(CENTRAL_PROBE_TIMEOUT)
            .build();

        public Builder includeLocalRepository(boolean enabled) {
            this.includeLocalRepository = enabled;
            return this;
        }

        public Builder includeMavenCentral(boolean enabled) {
            this.includeMavenCentral = enabled;
            return this;
        }

        public Builder localRepository(Path repositoryPath) {
            Objects.requireNonNull(repositoryPath, "repositoryPath");
            this.localRepositoryOverride = repositoryPath.toAbsolutePath().normalize();
            return this;
        }

        public Builder repository(RepositorySpec repositorySpec) {
            Objects.requireNonNull(repositorySpec, "repositorySpec");
            repositoriesByUrl.putIfAbsent(repositorySpec.url(), repositorySpec);
            return this;
        }

        public Builder repository(String id, String url) {
            return repository(RepositorySpec.of(id, url));
        }

        public Builder repositories(Collection<RepositorySpec> repositorySpecs) {
            Objects.requireNonNull(repositorySpecs, "repositorySpecs");
            repositorySpecs.forEach(this::repository);
            return this;
        }

        public Builder artifact(ArtifactSpec artifactSpec) {
            Objects.requireNonNull(artifactSpec, "artifactSpec");
            artifacts.add(artifactSpec);
            return this;
        }

        public Builder artifact(String notation) {
            return artifact(ArtifactSpec.parse(notation));
        }

        public Builder artifacts(Collection<ArtifactSpec> artifactSpecs) {
            Objects.requireNonNull(artifactSpecs, "artifactSpecs");
            artifactSpecs.forEach(this::artifact);
            return this;
        }

        public List<ArtifactSpec> artifacts() {
            return List.copyOf(artifacts);
        }

        public List<RepositorySpec> repositories() {
            return List.copyOf(resolveRepositories());
        }

        public void register(PluginClasspathBuilder classpathBuilder) {
            Objects.requireNonNull(classpathBuilder, "classpathBuilder");
            if (artifacts.isEmpty()) {
                return;
            }

            LinkedHashSet<ArtifactSpec> localCandidates = new LinkedHashSet<>();
            LinkedHashSet<ArtifactSpec> remoteCandidates = new LinkedHashSet<>();

            for (ArtifactSpec artifactSpec : artifacts) {
                Optional<ArtifactSpec> centralRelease = resolveCentralReleaseCandidate(artifactSpec);
                if (centralRelease.isPresent()) {
                    // Snapshot declared by plugin, but a release exists on central: prefer remote release.
                    remoteCandidates.add(centralRelease.get());
                } else {
                    localCandidates.add(artifactSpec);
                }
            }

            if (includeLocalRepository && !localCandidates.isEmpty()) {
                resolveFromLocalMaven(classpathBuilder, localCandidates);
            }

            remoteCandidates.addAll(localCandidates);
            if (remoteCandidates.isEmpty()) {
                return;
            }

            MavenLibraryResolver resolver = new MavenLibraryResolver();
            for (RepositorySpec repositorySpec : resolveRemoteRepositories()) {
                resolver.addRepository(repositorySpec.toRemoteRepository());
            }
            for (ArtifactSpec artifactSpec : remoteCandidates) {
                resolver.addDependency(new Dependency(artifactSpec.toDefaultArtifact(), null));
            }

            classpathBuilder.addLibrary(resolver);
        }

        private Optional<ArtifactSpec> resolveCentralReleaseCandidate(ArtifactSpec artifactSpec) {
            if (!includeMavenCentral || !artifactSpec.version().endsWith("-SNAPSHOT")) {
                return Optional.empty();
            }

            ArtifactSpec releaseCandidate = withoutSnapshotSuffix(artifactSpec);
            return existsOnMavenCentral(releaseCandidate) ? Optional.of(releaseCandidate) : Optional.empty();
        }

        private boolean existsOnMavenCentral(ArtifactSpec artifactSpec) {
            if (!"jar".equals(artifactSpec.extension())) {
                return false;
            }

            String groupPath = artifactSpec.groupId().replace('.', '/');
            String artifactBaseName = artifactSpec.classifier() == null
                ? artifactSpec.artifactId() + "-" + artifactSpec.version()
                : artifactSpec.artifactId() + "-" + artifactSpec.version() + "-" + artifactSpec.classifier();

            String baseUrl = RepositorySpec.mavenCentralMirror().url();
            String pomUrl = baseUrl + "/" + groupPath + "/" + artifactSpec.artifactId() + "/" + artifactSpec.version() + "/" + artifactBaseName + ".pom";
            return urlExists(pomUrl);
        }

        private boolean urlExists(String url) {
            try {
                HttpRequest headRequest = HttpRequest.newBuilder(URI.create(url))
                    .timeout(CENTRAL_PROBE_TIMEOUT)
                    .method("HEAD", HttpRequest.BodyPublishers.noBody())
                    .build();
                HttpResponse<Void> headResponse = HTTP_CLIENT.send(headRequest, HttpResponse.BodyHandlers.discarding());
                int status = headResponse.statusCode();
                if (status >= 200 && status < 300) {
                    return true;
                }
                if (status == 405 || status == 501) {
                    HttpRequest getRequest = HttpRequest.newBuilder(URI.create(url))
                        .timeout(CENTRAL_PROBE_TIMEOUT)
                        .GET()
                        .build();
                    HttpResponse<Void> getResponse = HTTP_CLIENT.send(getRequest, HttpResponse.BodyHandlers.discarding());
                    int getStatus = getResponse.statusCode();
                    return getStatus >= 200 && getStatus < 300;
                }
                return false;
            } catch (Exception ignored) {
                // Network / TLS / timeout errors must not break plugin loading; fallback to local strategy.
                return false;
            }
        }

        private ArtifactSpec withoutSnapshotSuffix(ArtifactSpec artifactSpec) {
            String version = artifactSpec.version();
            String releaseVersion = version.substring(0, version.length() - "-SNAPSHOT".length());
            return new ArtifactSpec(
                artifactSpec.groupId(),
                artifactSpec.artifactId(),
                releaseVersion,
                artifactSpec.classifier(),
                artifactSpec.extension()
            );
        }

        private void resolveFromLocalMaven(PluginClasspathBuilder classpathBuilder, LinkedHashSet<ArtifactSpec> unresolvedArtifacts) {
            Optional<Path> localRepository = this.localRepositoryOverride == null
                ? RepositorySpec.localRepositoryPath()
                : Optional.of(this.localRepositoryOverride);
            if (localRepository.isEmpty()) {
                return;
            }

            Path localRepositoryPath = localRepository.get();
            List<ArtifactSpec> resolvedLocally = new ArrayList<>();
            for (ArtifactSpec artifactSpec : unresolvedArtifacts) {
                resolveLocalJar(localRepositoryPath, artifactSpec).ifPresent(jarPath -> {
                    classpathBuilder.addLibrary(new JarLibrary(jarPath));
                    resolvedLocally.add(artifactSpec);
                });
            }

            unresolvedArtifacts.removeAll(resolvedLocally);
        }

        private Optional<Path> resolveLocalJar(Path localRepository, ArtifactSpec artifactSpec) {
            if (!"jar".equals(artifactSpec.extension())) {
                return Optional.empty();
            }

            String groupPath = artifactSpec.groupId().replace('.', '/');
            String fileName = artifactSpec.classifier() == null
                ? artifactSpec.artifactId() + "-" + artifactSpec.version() + ".jar"
                : artifactSpec.artifactId() + "-" + artifactSpec.version() + "-" + artifactSpec.classifier() + ".jar";

            Path versionDirectory = localRepository
                .resolve(groupPath)
                .resolve(artifactSpec.artifactId())
                .resolve(artifactSpec.version());

            Path candidate = versionDirectory.resolve(fileName);
            if (Files.isRegularFile(candidate)) {
                return Optional.of(candidate);
            }

            if (artifactSpec.version().endsWith("-SNAPSHOT")) {
                return findTimestampedSnapshotJar(versionDirectory, artifactSpec);
            }

            return Optional.empty();
        }

        private Optional<Path> findTimestampedSnapshotJar(Path versionDirectory, ArtifactSpec artifactSpec) {
            if (!Files.isDirectory(versionDirectory)) {
                return Optional.empty();
            }

            String baseVersion = artifactSpec.version().substring(0, artifactSpec.version().length() - "-SNAPSHOT".length());
            String prefix = artifactSpec.artifactId() + "-" + baseVersion + "-";
            String suffix = artifactSpec.classifier() == null ? ".jar" : "-" + artifactSpec.classifier() + ".jar";

            try (DirectoryStream<Path> stream = Files.newDirectoryStream(versionDirectory, artifactSpec.artifactId() + "-*.jar")) {
                for (Path jarFile : stream) {
                    String fileName = jarFile.getFileName().toString();
                    if (fileName.startsWith(prefix) && fileName.endsWith(suffix)) {
                        return Optional.of(jarFile);
                    }
                }
            } catch (IOException ignored) {
                return Optional.empty();
            }

            return Optional.empty();
        }

        private List<RepositorySpec> resolveRepositories() {
            Map<String, RepositorySpec> resolved = new LinkedHashMap<>();

            if (includeLocalRepository) {
                RepositorySpec.localMavenRepository().ifPresent(spec -> resolved.putIfAbsent(spec.url(), spec));
            }

            repositoriesByUrl.values().forEach(spec -> resolved.putIfAbsent(spec.url(), spec));

            if (includeMavenCentral) {
                RepositorySpec central = RepositorySpec.mavenCentralMirror();
                resolved.putIfAbsent(central.url(), central);
            }

            return new ArrayList<>(resolved.values());
        }

        private List<RepositorySpec> resolveRemoteRepositories() {
            List<RepositorySpec> resolved = new ArrayList<>();
            repositoriesByUrl.values().forEach(spec -> resolved.add(spec));
            if (includeMavenCentral) {
                resolved.add(RepositorySpec.mavenCentralMirror());
            }
            return new ArrayList<>(new LinkedHashSet<>(resolved));
        }
    }
}
