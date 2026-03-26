package xyz.imrine.paperloader;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Collection;
import java.util.List;

/**
 * Reusable PluginLoader base class for local-first runtime Maven dependencies.
 */
@SuppressWarnings("UnstableApiUsage")
@ParametersAreNonnullByDefault
public abstract class AbstractPaperLibraryLoader implements PluginLoader {

    @Override
    public final void classloader(PluginClasspathBuilder classpathBuilder) {
        PaperRuntimeLibraries.Builder builder = PaperRuntimeLibraries.builder()
            .includeLocalRepository(includeLocalRepository())
            .includeMavenCentral(includeMavenCentral());

        builder.repositories(repositories());
        builder.artifacts(artifacts());

        customize(builder);
        builder.register(classpathBuilder);
    }

    protected boolean includeLocalRepository() {
        return true;
    }

    protected boolean includeMavenCentral() {
        return true;
    }

    protected Collection<RepositorySpec> repositories() {
        return List.of();
    }

    protected abstract Collection<ArtifactSpec> artifacts();

    protected void customize(PaperRuntimeLibraries.Builder builder) {
        // Extension point for additional dynamic configuration.
    }
}

