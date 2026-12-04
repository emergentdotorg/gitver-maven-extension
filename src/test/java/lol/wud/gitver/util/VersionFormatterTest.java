package lol.wud.gitver.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import lol.wud.gitver.TestGit;
import lol.wud.gitver.git.GitSituation;
import lol.wud.gitver.maven.GitverSession;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VersionFormatterTest {

  @TempDir Path tempDir;

  private TestGit git;

  @BeforeEach
  void setUp() throws Exception {
    git = TestGit.init(tempDir);
  }

  @Test
  void noVersionWithoutTag() throws Exception {
    commit("init");

    assertThat(format()).isEmpty();
  }

  @Test
  void onTag_usesTagVersion() throws Exception {
    commit("init");
    tag("v1.2.3");

    assertThat(format()).contains("1.2.3");
  }

  @Test
  void onTag_keepsPrereleaseAndBuild() throws Exception {
    commit("init");
    tag("v1.2.3-rc.1+build.7");

    assertThat(format()).contains("1.2.3-rc.1+build.7");
  }

  @Test
  void pastPrereleaseTag_snapshotsTheRelease() throws Exception {
    commit("one");
    tag("v1.2.3-rc.1");
    commit("two");

    assertThat(format()).contains("1.2.3-SNAPSHOT");
  }

  @Test
  void dirtyOnPrereleaseTag_snapshotsTheRelease() throws Exception {
    commit("one");
    tag("v1.2.3-rc.1");
    Files.writeString(tempDir.resolve("untracked.txt"), "x");

    assertThat(format()).contains("1.2.3.dirty-SNAPSHOT");
  }

  @Test
  void ignoresTagsThatAreNotVersions() throws Exception {
    commit("one");
    tag("v1.2.3");
    commit("two");
    tag("v1.3");
    tag("deploy-prod");
    tag("2024.01");

    assertThat(format()).contains("1.2.4-SNAPSHOT");
  }

  @Test
  void noVersionWhenOnlyNonVersionTags() throws Exception {
    commit("init");
    tag("v1.2");
    tag("release");

    assertThat(format()).isEmpty();
  }

  @Test
  void pastTag_incrementsPatchAndAddsSnapshot() throws Exception {
    commit("one");
    tag("v1.2.3");
    commit("two");

    assertThat(format()).contains("1.2.4-SNAPSHOT");
  }

  @Test
  void dirtyOnTag_incrementsPatchAndAddsSnapshot() throws Exception {
    commit("one");
    tag("v1.2.3");
    Files.writeString(tempDir.resolve("untracked.txt"), "x");
    assertThat(format()).contains("1.2.4.dirty-SNAPSHOT");
  }

  @Test
  void untrackedGitverPomsAreNotDirty() throws Exception {
    Files.createDirectories(tempDir.resolve("module"));
    commit("one");
    tag("v1.2.3");
    Files.writeString(tempDir.resolve(".gitver-pom.xml"), "x");
    Files.writeString(tempDir.resolve("module/.gitver-pom.xml"), "x");

    assertThat(format()).contains("1.2.3");
  }

  private Optional<String> format() {
    GitverSession session = GitverSession.from(new DefaultMavenExecutionRequest());
    GitSituation situation =
        GitSituation.factory(session)
            .create(tempDir)
            .orElseThrow(
                () -> new IllegalArgumentException("Unable to find git root from: " + tempDir));
    return new VersionFormatter(situation).formatVersion();
  }

  private void commit(String message) throws Exception {
    git.commit(message);
  }

  private void tag(String name) throws Exception {
    git.tag(name);
  }
}
