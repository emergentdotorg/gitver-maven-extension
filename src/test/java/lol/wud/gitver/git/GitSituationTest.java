package lol.wud.gitver.git;

import static java.util.Objects.requireNonNull;
import static lol.wud.gitver.git.GitSituation.GITVER_POM_XML_PATH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lol.wud.gitver.TestGit;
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
    Files.createDirectories(tempDir.resolve("target"));
  }

  @Test
  void create_outsideRepository() {
    File pomFile = new File(tempDir.getRoot().toFile(), "pom.xml");
    // the file system root is not inside a git repository
    assertThat(create(Map.of(), Map.of(), pomFile)).isNull();
  }

  @Test
  void create_usesEnvironmentForRootDiscovery() throws Exception {
    Path sub = Files.createDirectories(tempDir.resolve("sub"));
    Map<String, String> env = new HashMap<>();
    env.put("PATH", System.getenv("PATH"));
    env.put("HOME", System.getenv("HOME"));
    env.put("GIT_CEILING_DIRECTORIES", tempDir.toRealPath().toString());

    assertThat(GitSituation.create(sub, env)).isEmpty();
    assertThat(GitSituation.create(sub, Map.of("PATH", env.get("PATH"), "HOME", env.get("HOME"))))
        .isPresent();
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

    assertThat(format()).contains("1.2.3-SNAPSHOT");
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
    assertThat(format()).contains("1.2.4-SNAPSHOT");
  }

  @Test
  void untrackedGitverPomsAreNotDirty() throws Exception {
    Files.createDirectories(tempDir.resolve("module/target"));
    commit("one");
    tag("v1.2.3");
    Files.writeString(tempDir.resolve(GITVER_POM_XML_PATH), "x");
    Files.writeString(tempDir.resolve("module").resolve(GITVER_POM_XML_PATH), "x");

    assertThat(format()).contains("1.2.3");
  }

  @Test
  void untrackedOtherFilesUnderTargetAreDirty() throws Exception {
    commit("one");
    tag("v1.2.3");
    Files.writeString(tempDir.resolve("target/other.txt"), "x");
    assertThat(format()).contains("1.2.4-SNAPSHOT");
  }

  @Test
  void untrackedOtherFilesUnderModuleTargetAreDirty() throws Exception {
    Files.createDirectories(tempDir.resolve("module/target"));
    commit("one");
    tag("v1.2.3");
    Files.writeString(tempDir.resolve("module/target/other.txt"), "x");
    assertThat(format()).contains("1.2.4-SNAPSHOT");
  }

  @Test
  void modifiedTrackedFileUnderTargetIsDirty() throws Exception {
    Files.writeString(tempDir.resolve("target/tracked.txt"), "a");
    git.addAll();
    commit("one");
    tag("v1.2.3");
    Files.writeString(tempDir.resolve("target/tracked.txt"), "b");
    assertThat(format()).contains("1.2.4-SNAPSHOT");
  }

  @Test
  void create_emptyTagOverrideFallsBackToDescribe() throws Exception {
    commit("one");
    tag("v1.2.3");
    commit("two");
    GitSituation situation = create(Map.of(), Map.of("GIT_TAG", ""));
    assertThat(situation.tag()).isEqualTo("v1.2.3");
    assertThat(situation.distance()).isEqualTo(1);
    assertThat(situation.revision()).contains("1.2.4-SNAPSHOT");
  }

  @Test
  void create_tagOverrideWithAndWithoutPrefixGivesSameRevision() {
    GitSituation prefixed = create(Map.of(), Map.of("GIT_TAG", "v3.1.4"));
    GitSituation bare = create(Map.of(), Map.of("GIT_TAG", "3.1.4"));
    assertThat(bare.tag()).isEqualTo("3.1.4");
    assertThat(prefixed.revision()).contains("3.1.4");
    assertThat(bare.revision()).isEqualTo(prefixed.revision());
  }

  @Test
  void create_skipsSeveralNonVersionTagsAcrossCommits() throws Exception {
    tag("v0.9.0");
    commit("one");
    tag("1.0_final");
    tag("v2.x");
    commit("two");
    tag("v1.2.3.4");
    tag("1.0.0-");
    tag("v01.0.0");
    commit("three");
    tag("9.nightly");
    GitSituation situation = create(Map.of(), Map.of());
    assertThat(situation.tag()).isEqualTo("v0.9.0");
    assertThat(situation.distance()).isEqualTo(3);
    assertThat(situation.revision()).contains("0.9.1-SNAPSHOT");
  }

  @Test
  void create_ignoresVersionTagOnlyReachableThroughMergedBranch() throws Exception {
    tag("v1.0.0");
    git("checkout", "-b", "side");
    commit("side");
    tag("v2.0.0");
    git("checkout", TestGit.MASTER);
    commit("main");
    git("merge", "--no-ff", "--no-edit", "side");
    GitSituation situation = create(Map.of(), Map.of());
    assertThat(situation.tag()).isEqualTo("v1.0.0");
    assertThat(situation.distance()).isEqualTo(2);
    assertThat(situation.revision()).contains("1.0.1-SNAPSHOT");
  }

  @Test
  void dirtyPastTag_incrementsPatchAndAddsSnapshot() throws Exception {
    commit("one");
    tag("v1.2.3");
    commit("two");
    Files.writeString(tempDir.resolve("untracked.txt"), "x");

    assertThat(format()).contains("1.2.4-SNAPSHOT");
  }

  @Test
  void pastMajorMinorTag_incrementsMinorAndAddsSnapshot() throws Exception {
    commit("one");
    tag("v1.2");
    commit("two");

    assertThat(format()).contains("1.3-SNAPSHOT");
  }

  @Test
  void pastMajorTag_incrementsMajorAndAddsSnapshot() throws Exception {
    commit("one");
    tag("v1");
    commit("two");

    assertThat(format()).contains("2-SNAPSHOT");
  }

  @Test
  void modifiedTrackedGitverPomIsNotDirty() throws Exception {
    Files.writeString(tempDir.resolve(GITVER_POM_XML_PATH), "x");
    git.addAll();
    commit("one");
    tag("v1.2.3");
    Files.writeString(tempDir.resolve(GITVER_POM_XML_PATH), "y");

    assertThat(format()).contains("1.2.3");
  }

  @Test
  void description_tagged() throws Exception {
    commit("one");
    tag("v1.2.3");
    commit("two");
    String head = git("rev-parse", "--short=7", "HEAD");

    assertThat(create(Map.of(), Map.of()).description()).isEqualTo("v1.2.3-1-g" + head);
  }

  @Test
  void description_untagged() throws Exception {
    commit("one");
    String head = git("rev-parse", "--short=7", "HEAD");

    assertThat(create(Map.of(), Map.of()).description()).isEqualTo("root-2-g" + head);
  }

  @Test
  void description_tagOverride() throws Exception {
    String head = git("rev-parse", "--short=7", "HEAD");

    assertThat(create(Map.of(), Map.of("GIT_TAG", "v3.1.4")).description())
        .isEqualTo("v3.1.4-0-g" + head);
  }

  private Optional<String> format() {
    GitSituation situation = create(Map.of(), Map.of());
    return situation.revision();
  }

  private void commit(String message) throws Exception {
    git.commit(message);
  }

  private void tag(String name) throws Exception {
    git.tag(name);
  }

  private String git(String... args) throws Exception {
    List<String> command = new ArrayList<>(List.of("git"));
    command.addAll(List.of(args));
    Process process =
        new ProcessBuilder(command).directory(tempDir.toFile()).redirectErrorStream(true).start();
    String output =
        new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
    if (process.waitFor() != 0) {
      throw new IllegalStateException("git " + String.join(" ", args) + " failed: " + output);
    }
    return output;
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
    return create(userProperties, env, pomFile.toPath());
  }

  private static @Nullable GitSituation create(
      Map<String, String> userProperties, @Nullable Map<String, String> env, Path pomFile) {
    MavenExecutionRequest request = new DefaultMavenExecutionRequest();
    userProperties.forEach(request.getUserProperties()::setProperty);
    return GitSituation.create(pomFile, env).orElse(null);
  }
}
