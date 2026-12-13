package lol.wud.gitver.maven;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import lol.wud.gitver.TestGit;
import lol.wud.gitver.git.GitSituation;
import lol.wud.gitver.util.GitverException;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.apache.maven.project.MavenProject;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GitverSessionTest {

  @TempDir Path tempDir;

  private GitverSession session;

  @BeforeEach
  void setUp() {
    session = GitverSession.from(new DefaultMavenExecutionRequest());
  }

  @Test
  void resolvesOwnProperty() throws Exception {
    Model root = model(tempDir, "1.0.0", null);

    assertThat(getActual(root)).contains("1.0.0");
  }

  @Test
  void userPropertyWins() throws Exception {
    session.getUserProperties().setProperty(Constants.REVISION, "9.9.9");
    Model root = model(tempDir, "1.0.0", null);

    assertThat(getActual(root)).contains("9.9.9");
  }

  @Test
  void setDefaultRevision_doesNotOverrideExplicitProperty() {
    session.getUserProperties().setProperty(Constants.REVISION, "9.9.9");
    session.setDefaultRevision(() -> "1.2.3");

    assertThat(session.getUserProperties().getProperty(Constants.REVISION)).isEqualTo("9.9.9");
  }

  @Test
  void ownPropertyOverridesParent() throws Exception {
    Model root = model(tempDir, "1.0.0", null);
    Model module = model(tempDir.resolve("module"), "2.0.0", null);
    getActual(root);

    assertThat(getActual(module)).contains("2.0.0");
  }

  @Test
  void setDefaultRevision_setsUserPropertyWhenAbsent() {
    session.setDefaultRevision(() -> "1.2.3");

    assertThat(session.getUserProperties().getProperty(Constants.REVISION)).isEqualTo("1.2.3");
  }

  @Test
  void setDefaultRevision_doesNotComputeWhenPropertyPresent() {
    session.getSystemProperties().setProperty(Constants.REVISION, "9.9.9");
    session.setDefaultRevision(
        () -> {
          throw new AssertionError("supplier must not be called");
        });

    assertThat(session.getUserProperties()).doesNotContainKey(Constants.REVISION);
  }

  @Test
  void setDefaultRevision_doesNotOverrideSystemProperty() {
    session.getSystemProperties().setProperty(Constants.REVISION, "9.9.9");
    session.setDefaultRevision(() -> "1.2.3");

    assertThat(session.getUserProperties()).doesNotContainKey(Constants.REVISION);
    assertThat(session.getSystemProperties().getProperty(Constants.REVISION)).isEqualTo("9.9.9");
  }

  @Test
  void revision_onVersionTag() throws Exception {
    TestGit git = repoWithMvnDirectory();
    git.tag("v1.2.3");

    assertThat(sessionFor(tempDir).revision()).contains("1.2.3");
  }

  @Test
  void revision_pastVersionTag() throws Exception {
    TestGit git = repoWithMvnDirectory();
    git.tag("v1.2.3");
    git.commit("next");

    assertThat(sessionFor(tempDir).revision()).contains("1.2.4-SNAPSHOT");
  }

  @Test
  void revision_fromSubdirectory() throws Exception {
    TestGit git = repoWithMvnDirectory();
    git.tag("v1.2.3");
    Path module = Files.createDirectories(tempDir.resolve("module"));

    assertThat(sessionFor(module).revision()).contains("1.2.3");
  }

  @Test
  void revision_emptyWithoutTag() throws Exception {
    repoWithMvnDirectory();

    assertThat(sessionFor(tempDir).revision()).isEmpty();
  }

  @Test
  void revision_emptyWithoutMvnDirectory() throws Exception {
    TestGit git = TestGit.init(tempDir).commit("init");
    git.tag("v1.2.3");

    assertThat(sessionFor(tempDir).revision()).isEmpty();
  }

  @Test
  void revision_emptyWithoutBaseDirectoryOrProject() {
    assertThat(session.revision()).isEmpty();
  }

  @Test
  void revision_fallsBackToProjectBasedir() throws Exception {
    TestGit git = repoWithMvnDirectory();
    git.tag("v1.2.3");
    MavenExecutionRequest request = new DefaultMavenExecutionRequest();
    MavenProject project = new MavenProject();
    project.setFile(tempDir.resolve(Constants.POM_XML).toFile());
    request.getProjectBuildingRequest().setProject(project);

    assertThat(request.getBaseDirectory()).isNull();
    assertThat(GitverSession.from(request).revision()).contains("1.2.3");
  }

  @Test
  void revision_isComputedOnce() throws Exception {
    TestGit git = repoWithMvnDirectory();
    git.tag("v1.2.3");
    GitverSession gitverSession = sessionFor(tempDir);
    assertThat(gitverSession.revision()).contains("1.2.3");

    git.commit("next");
    git.tag("v2.0.0");

    assertThat(gitverSession.revision()).contains("1.2.3");
    assertThat(sessionFor(tempDir).revision()).contains("2.0.0");
  }

  @Test
  void gitSituation_disabledByEnvironment() throws Exception {
    repoWithMvnDirectory().tag("v1.2.3");

    assertThat(gitSituation(Map.of("GITVER_DISABLE", "true"))).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"TRUE", "True"})
  void gitSituation_disableIsCaseInsensitive(String value) throws Exception {
    repoWithMvnDirectory().tag("v1.2.3");

    assertThat(gitSituation(Map.of("GITVER_DISABLE", value))).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"false", "", "yes", "1", "no"})
  void gitSituation_otherValuesDoNotDisable(String value) throws Exception {
    repoWithMvnDirectory().tag("v1.2.3");

    assertThat(revision(Map.of("GITVER_DISABLE", value))).contains("1.2.3");
  }

  @Test
  void gitSituation_enabledWithoutVariable() throws Exception {
    repoWithMvnDirectory().tag("v1.2.3");

    assertThat(revision(Map.of())).contains("1.2.3");
  }

  @Test
  void gitSituation_disabledEvenWithoutBaseDirectory() {
    assertThat(GitverSession.gitSituation(Optional.empty(), Map.of("GITVER_DISABLE", "true")))
        .isEmpty();
  }

  @Test
  void gitSituation_gitTagOverridesDescribe() throws Exception {
    repoWithMvnDirectory().tag("v1.2.3");

    assertThat(revision(Map.of("GIT_TAG", "v2.0.0"))).contains("2.0.0");
  }

  @Test
  void gitSituation_gitTagWithoutPrefix() throws Exception {
    repoWithMvnDirectory().tag("v1.2.3");

    assertThat(revision(Map.of("GIT_TAG", "2.0.0-rc.1"))).contains("2.0.0-rc.1");
  }

  @Test
  void gitSituation_gitTagInUntaggedRepository() throws Exception {
    repoWithMvnDirectory();

    assertThat(revision(Map.of("GIT_TAG", "v3.1.4"))).contains("3.1.4");
  }

  @Test
  void gitSituation_emptyGitTagIsIgnored() throws Exception {
    repoWithMvnDirectory().tag("v1.2.3");

    assertThat(revision(Map.of("GIT_TAG", ""))).contains("1.2.3");
  }

  @Test
  void gitSituation_gitTagOnDirtyTree() throws Exception {
    repoWithMvnDirectory().tag("v1.2.3");
    Files.writeString(tempDir.resolve("untracked.txt"), "dirty");

    assertThat(revision(Map.of("GIT_TAG", "v2.0.0"))).contains("2.0.0.dirty");
  }

  @Test
  void gitSituation_rejectsGitTagThatIsNotAVersion() throws Exception {
    repoWithMvnDirectory().tag("v1.2.3");

    assertThatThrownBy(() -> revision(Map.of("GIT_TAG", "deploy-prod")))
        .isInstanceOf(GitverException.class)
        .hasMessageContaining("GIT_TAG 'deploy-prod'");
  }

  @Test
  void gitSituation_disableWinsOverGitTag() throws Exception {
    repoWithMvnDirectory().tag("v1.2.3");

    assertThat(gitSituation(Map.of("GITVER_DISABLE", "true", "GIT_TAG", "v2.0.0"))).isEmpty();
  }

  private Optional<String> revision(Map<String, String> overrides) {
    return gitSituation(overrides).flatMap(GitSituation::revision);
  }

  private Optional<GitSituation> gitSituation(Map<String, String> overrides) {
    Map<String, String> env = new HashMap<>(System.getenv());
    env.remove("GIT_TAG");
    env.remove("GITVER_DISABLE");
    env.putAll(overrides);
    return GitverSession.gitSituation(Optional.of(tempDir), env);
  }

  private TestGit repoWithMvnDirectory() throws Exception {
    TestGit git = TestGit.init(tempDir);
    Files.writeString(
        Files.createDirectories(tempDir.resolve(".mvn")).resolve("maven.config"), "-B\n");
    git.addAll();
    return git.commit("init");
  }

  private static GitverSession sessionFor(Path baseDirectory) {
    MavenExecutionRequest request = new DefaultMavenExecutionRequest();
    request.setBaseDirectory(baseDirectory.toFile());
    return GitverSession.from(request);
  }

  private Optional<String> getActual(Model root) {
    return Optional.of(Coords.of(TestInterpolator.interpolate(session, root)).version());
  }

  private static Model model(Path dir, @Nullable String revision, @Nullable String relativePath)
      throws IOException {
    Files.createDirectories(dir);
    Model model = new Model();
    model.setArtifactId(dir.getFileName().toString());
    model.setVersion(Constants.REVISION_EXPRESSION);
    model.setPomFile(dir.resolve(Constants.POM_XML).toFile());
    if (revision != null) {
      model.getProperties().setProperty(Constants.REVISION, revision);
    }
    Parent parent = new Parent();
    parent.setArtifactId("parent");
    parent.setRelativePath(relativePath);
    model.setParent(parent);
    return model;
  }
}
