package xyz.imrine.example;

import java.util.List;
import xyz.imrine.paperloader.AbstractPaperLibraryLoader;
import xyz.imrine.paperloader.ArtifactSpec;

public final class ExamplePluginLoader extends AbstractPaperLibraryLoader {

    @Override
    protected List<ArtifactSpec> artifacts() {
        return List.of(
                // Will check on maven central if a non-SNAPSHOT version is available, and fall back to the snapshot if not.
                ArtifactSpec.parse("xyz.imrine:kash-helper-common:0.0.1-SNAPSHOT"),
                ArtifactSpec.parse("xyz.imrine:kash-helper-paper:0.0.1-SNAPSHOT"),
                ArtifactSpec.parse("com.fasterxml.jackson.core:jackson-databind:2.20.0-SNAPSHOT")/*,
                ArtifactSpec.parse("org.mariadb.jdbc:mariadb-java-client:3.3.3"),
                ArtifactSpec.parse("mysql:mysql-connector-java:8.0.29"),
                ArtifactSpec.parse("com.zaxxer:HikariCP:5.0.1") */
                // Add this later
        );
    }
}
