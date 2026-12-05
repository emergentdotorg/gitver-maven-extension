package lol.wud.gitver.git;

import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import lol.wud.gitver.TestGit;
import lol.wud.gitver.maven.GitverSession;
import lol.wud.gitver.util.GitverException;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.MavenExecutionRequest;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GitSituationTest {

  @TempDir Path tempDir;

  private TestGit git;

  @BeforeEach
  void setUp() throws Exception {
    git = TestGit.init(tempDir).commit("init");
  }

  @Test
  void create_outsideRepository() {
    File pomFile = new File(tempDir.getRoot().toFile(), "pom.xml");
    // the file system root is not inside a git repository
    assertThat(create(Map.of(), Map.of(), pomFile)).isNull();
  }

  @Test
  void create_fromRepository() throws Exception {
    GitSituation situation = create(Map.of(), Map.of());
    assertThat(situation.root().toRealPath()).isEqualTo(tempDir.toRealPath());
    assertThat(situation.tag()).isEqualTo("root");
  }

  @Test
  void create_tagOverride() {
    GitSituation situation = create(Map.of(), Map.of("GIT_TAG", "v3.1.4"));
    assertThat(situation.tag()).isEqualTo("v3.1.4");
    assertThat(situation.distance()).isZero();
  }

  @Test
  void create_rejectsTagOverrideThatIsNotAVersion() {
    GitSituation situation = create(Map.of(), Map.of("GIT_TAG", "v3.01"));
    assertThatThrownBy(situation::tag)
        .isInstanceOf(GitverException.class)
        .hasMessageContaining("GIT_TAG 'v3.01'");
  }

  @Test
  void create_skipsNewerTagsThatAreNotVersions() throws Exception {
    TestGit git = TestGit.open(tempDir);
    git.tag("v1.0.0");
    git.commit("two");
    git.tag("v1.01");
    git.tag("v1.1.0_final");
    git.commit("three");
    GitSituation situation = create(Map.of(), Map.of());
    assertThat(situation.tag()).isEqualTo("v1.0.0");
    assertThat(situation.distance()).isEqualTo(2);
  }

  @Test
  void create_countsCommitsWithoutTag() throws Exception {
    TestGit.open(tempDir).commit("two");
    GitSituation situation = create(Map.of(), Map.of());
    assertThat(situation.tag()).isEqualTo("root");
    assertThat(situation.distance()).isEqualTo(2);
  }

  @Test
  void create_tagWithDashes() throws Exception {
    TestGit git = TestGit.init(tempDir.resolve("dashes"));
    git.commit("one");
    git.tag("v1.2.3-rc-1");
    git.commit("two");
    GitSituation situation =
        requireNonNull(create(Map.of(), Map.of(), tempDir.resolve("dashes/pom.xml").toFile()));
    assertThat(situation.tag()).isEqualTo("v1.2.3-rc-1");
    assertThat(situation.distance()).isEqualTo(1);
  }

  @Test
  void create_repositoryWithoutCommits() throws Exception {
    Path empty = Files.createDirectories(tempDir.resolve("empty"));
    TestGit.init(empty);
    GitSituation situation =
        requireNonNull(create(Map.of(), Map.of(), empty.resolve("pom.xml").toFile()));
    assertThat(situation.tag()).isEqualTo("root");
    assertThat(situation.distance()).isZero();
  }

  @Test
  void create_missingDirectory() {
    GitSituation situation = create(tempDir.resolve("nope/pom.xml"));
    assertThat(situation).isNotNull();
    assertThat(situation.tag()).isEqualTo("root");
    assertThat(situation.distance()).isEqualTo(1);
  }

  @Test
  void noVersionWithoutTag() throws Exception {
    assertThat(format()).isEmpty();
  }

  @Test
  void onTag_usesTagVersion() throws Exception {
    tag("v1.2.3");

    assertThat(format()).contains("1.2.3");
  }

  @Test
  void onTag_keepsPrereleaseAndBuild() throws Exception {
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
    tag("v1.03");
    tag("deploy-prod");
    tag("2024.01");

    assertThat(format()).contains("1.2.4-SNAPSHOT");
  }

  @Test
  void noVersionWhenOnlyNonVersionTags() throws Exception {
    tag("v1.2");
    tag("release");

    assertThat(format()).contains("1.2");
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
    GitSituation situation = create(Map.of(), Map.of());
    return situation.formatVersion();
  }

  private void commit(String message) throws Exception {
    git.commit(message);
  }

  private void tag(String name) throws Exception {
    git.tag(name);
  }

  private GitSituation create(Path path) {
    return requireNonNull(
        create(Map.of(), Map.of(), path.toFile()),
        () -> "Unable to find git root from: " + tempDir);
  }

  private GitSituation create(Map<String, String> userProperties, Map<String, String> env) {
    return requireNonNull(
        create(userProperties, env, tempDir.resolve("pom.xml").toFile()),
        () -> "Unable to find git root from: " + tempDir);
  }

  private static @Nullable GitSituation create(
      Map<String, String> userProperties, @Nullable Map<String, String> env, File pomFile) {
    MavenExecutionRequest request = new DefaultMavenExecutionRequest();
    userProperties.forEach(request.getUserProperties()::setProperty);
    GitverSession session = GitverSession.from(request);
    return GitSituation.factory(session).withEnvironment(env).create(pomFile).orElse(null);
  }
}
