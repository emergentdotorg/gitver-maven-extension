package lol.wud.gitver.maven;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class MavenUtilTest {

    @Test
    void gitverCoords() {
        Coords coords = MavenUtil.gitverCoords();
        assertThat(coords).isNotNull();
        assertThat(coords.groupId()).isEqualTo("lol.wud.gitver");
        assertThat(coords.artifactId()).isEqualTo("gitver-maven-extension");
        assertThat(coords.version()).isNotBlank();
    }
}
