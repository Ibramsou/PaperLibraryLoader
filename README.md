# paper-library-loader

Small Java 21 library for Paper plugins to resolve Maven artifacts at runtime with a local-first strategy in development and clean fallback behavior in production.

## Goals

- Keep runtime loading setup minimal and readable.
- Support Paper `PluginLoader` (Paper 1.21.x).
- Use local Maven (`~/.m2/repository`) automatically when available.
- Fallback to Maven Central mirror when local is missing or incomplete.
- Allow custom repositories.
- Avoid duplicate artifacts and repositories.

## Project layout

- `paper-runtime-loader`: the reusable runtime loader library (`xyz.imrine:paper-runtime-loader`).
- `example-plugin`: minimal Paper plugin showing integration.

## Installation

### Gradle

```groovy
dependencies {
    implementation("xyz.imrine:paper-runtime-loader:<version>")
    compileOnly("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")
}
```

## API overview

Core types:

- `PaperRuntimeLibraries`: fluent configuration and registration.
- `AbstractPaperLibraryLoader`: reusable base class for `PluginLoader`.
- `ArtifactSpec`: immutable Maven coordinates.
- `RepositorySpec`: immutable repository description.

### Artifact notation

Supported notations:

- `groupId:artifactId:version`
- `groupId:artifactId:version:classifier`
- `groupId:artifactId:version@extension`
- `groupId:artifactId:version:classifier@extension`

## Minimal usage with PluginLoader

```java
package my.plugin;

import java.util.List;
import xyz.imrine.paperloader.AbstractPaperLibraryLoader;
import xyz.imrine.paperloader.ArtifactSpec;

public final class MyPluginLoader extends AbstractPaperLibraryLoader {

    @Override
    protected List<ArtifactSpec> artifacts() {
        return List.of(
            ArtifactSpec.parse("com.google.code.gson:gson:2.11.0")
        );
    }
}
```

`paper-plugin.yml`:

```yaml
name: MyPlugin
version: 1.0.0
main: my.plugin.MyPlugin
loader: my.plugin.MyPluginLoader
api-version: '1.21'
```

## Local-first behavior

By default, repository resolution order is:

1. Local Maven repository (if present)
2. Custom repositories you add
3. Maven Central mirror (`MavenLibraryResolver.MAVEN_CENTRAL_DEFAULT_MIRROR`)

Override local repository path:

- System property: `paper.runtime.localRepository`
- Environment variable: `PAPER_RUNTIME_LOCAL_REPOSITORY`

Example:

```bash
./gradlew :example-plugin:build -Dpaper.runtime.localRepository=/custom/m2/repository
```

## Central-only behavior

Disable local repository for production-only remote resolution:

```java
PaperRuntimeLibraries.builder()
    .includeLocalRepository(false)
    .artifact("com.google.code.gson:gson:2.11.0")
    .register(classpathBuilder);
```

Or in `AbstractPaperLibraryLoader`:

```java
@Override
protected boolean includeLocalRepository() {
    return false;
}
```

## Build and test

```bash
./gradlew clean test
./gradlew :example-plugin:build
```

Publish library locally:

```bash
./gradlew :paper-runtime-loader:publishToMavenLocal
```

## Maven Central publishing setup

The library module (`paper-runtime-loader`) is preconfigured for `maven-publish` + `signing`.

Provide credentials/properties (for example in `~/.gradle/gradle.properties`):

```properties
ossrhUsername=your-ossrh-user
ossrhPassword=your-ossrh-password
signingInMemoryKey=-----BEGIN PGP PRIVATE KEY BLOCK-----...-----END PGP PRIVATE KEY BLOCK-----
signingInMemoryKeyPassword=your-signing-password
```

Then publish:

```bash
./gradlew :paper-runtime-loader:publish
```

## Architecture choices (brief)

- Uses Paper's built-in `MavenLibraryResolver` to avoid adding a heavy resolver dependency stack.
- Keeps API very small (4 public core types) and immutable where possible.
- Dedupes repositories by normalized URL and artifacts by full coordinate identity.
- Provides a base class for ergonomic plugin usage without forcing framework complexity.

## Known limits (MVP)

- Dependency exclusions and advanced conflict strategies are not exposed yet.
- Snapshot update policies are basic (repository-level defaults).
- For local-only artifacts, the loader currently adds the local jar directly; transitive dependencies are still resolved through remote repositories.
- No structured fallback/reporting hooks yet (only Paper resolver logs).
- Focused on `PluginLoader` path (Bootstrap support planned later).

## Phase 2 ideas

1. Add optional `PluginBootstrap` integration helper.
2. Add snapshot tuning (`always`, `daily`, `never`) per repository.
3. Add explicit diagnostics API (what resolved from local vs remote, fallback path).
4. Add pluggable dev/prod strategies (`LOCAL_FIRST`, `CENTRAL_ONLY`, `CUSTOM_ORDER`).
5. Add optional exclusion/relocation helpers for complex dependency graphs.
