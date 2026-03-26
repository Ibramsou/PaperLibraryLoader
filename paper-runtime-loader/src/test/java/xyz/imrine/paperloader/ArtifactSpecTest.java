package xyz.imrine.paperloader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class ArtifactSpecTest {

    @Test
    void parseSimpleNotation() {
        ArtifactSpec spec = ArtifactSpec.parse("com.google.code.gson:gson:2.11.0");

        assertEquals("com.google.code.gson", spec.groupId());
        assertEquals("gson", spec.artifactId());
        assertEquals("2.11.0", spec.version());
        assertEquals(null, spec.classifier());
        assertEquals("jar", spec.extension());
    }

    @Test
    void parseClassifierAndExtension() {
        ArtifactSpec spec = ArtifactSpec.parse("org.sample:demo:1.0.0:all@zip");

        assertEquals("all", spec.classifier());
        assertEquals("zip", spec.extension());
        assertEquals("org.sample:demo:1.0.0:all@zip", spec.notation());
    }

    @Test
    void rejectInvalidNotation() {
        assertThrows(IllegalArgumentException.class, () -> ArtifactSpec.parse("broken-notation"));
    }
}

