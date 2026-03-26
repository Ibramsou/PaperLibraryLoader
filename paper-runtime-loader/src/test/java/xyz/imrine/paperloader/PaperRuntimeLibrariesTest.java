package xyz.imrine.paperloader;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class PaperRuntimeLibrariesTest {

    @Test
    void deduplicatesArtifacts() {
        PaperRuntimeLibraries.Builder builder = PaperRuntimeLibraries.builder()
            .includeLocalRepository(false)
            .includeMavenCentral(false)
            .artifact("com.google.code.gson:gson:2.11.0")
            .artifact(ArtifactSpec.parse("com.google.code.gson:gson:2.11.0"));

        assertEquals(1, builder.artifacts().size());
    }

    @Test
    void deduplicatesRepositoriesByUrl() {
        PaperRuntimeLibraries.Builder builder = PaperRuntimeLibraries.builder()
            .includeLocalRepository(false)
            .includeMavenCentral(false)
            .repositories(List.of(
                RepositorySpec.of("first", "https://repo.example.org/maven2"),
                RepositorySpec.of("second", "https://repo.example.org/maven2/")
            ));

        assertEquals(1, builder.repositories().size());
    }
}

