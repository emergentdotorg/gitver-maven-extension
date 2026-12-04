package lol.wud.gitver.git;

import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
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

  @BeforeEach
  void setUp() throws Exception {
    TestGit.init(tempDir).commit("init");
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
    GitSituation situation = create(Map.of(), Map.of("GIT_TAG", "v3.1"));
    assertThatThrownBy(situation::tag)
        .isInstanceOf(GitverException.class)
        .hasMessageContaining("GIT_TAG 'v3.1'");
  }

  @Test
  void create_skipsNewerTagsThatAreNotVersions() throws Exception {
    TestGit git = TestGit.open(tempDir);
    git.tag("v1.0.0");
    git.commit("two");
    git.tag("v1.1");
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

  private GitSituation create(Path path) {
    return requireNonNull(create(Map.of(), Map.of(), path.toFile()));
  }

  private GitSituation create(Map<String, String> userProperties, Map<String, String> env) {
    return requireNonNull(create(userProperties, env, tempDir.resolve("pom.xml").toFile()));
  }

  private static @Nullable GitSituation create(
      Map<String, String> userProperties, @Nullable Map<String, String> env, File pomFile) {
    MavenExecutionRequest request = new DefaultMavenExecutionRequest();
    userProperties.forEach(request.getUserProperties()::setProperty);
    GitverSession session = GitverSession.from(request);
    return GitSituation.factory(session).withEnvironment(env).create(pomFile).orElse(null);
  }
}
