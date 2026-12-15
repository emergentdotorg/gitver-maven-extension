package lol.wud.gitver.maven;

import static lol.wud.gitver.maven.Constants.GITVER_POM_XML_PATH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.maven.model.Build;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.locator.DefaultModelLocator;
import org.apache.maven.project.MavenProject;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UpdatePomMojoTest {

  private static final String REVISION_POM =
      """
      <project>
        <modelVersion>4.0.0</modelVersion>
        <groupId>test.group</groupId>
        <artifactId>project</artifactId>
        <version>${revision}</version>
        <properties>
          <revision>0.0.0-SNAPSHOT</revision>
        </properties>
      </project>
      """;

  private static final String PARENT_REVISION_POM =
      """
      <project>
        <modelVersion>4.0.0</modelVersion>
        <parent>
          <groupId>test.group</groupId>
          <artifactId>parent</artifactId>
          <version>${revision}</version>
        </parent>
        <artifactId>child</artifactId>
      </project>
      """;

  private static final String FIXED_VERSION_POM =
      """
      <project>
        <modelVersion>4.0.0</modelVersion>
        <groupId>test.group</groupId>
        <artifactId>project</artifactId>
        <version>1.0.0</version>
      </project>
      """;

  @TempDir Path tempDir;

  @Test
  void asPluginWithExecution() {
    Plugin plugin = UpdatePomMojo.asPluginWithExecution();

    Coords coords = MavenUtil.gitverCoords();
    assertThat(plugin.getGroupId()).isEqualTo(coords.groupId());
    assertThat(plugin.getArtifactId()).isEqualTo(coords.artifactId());
    assertThat(plugin.getVersion()).isEqualTo(coords.version());
    assertThat(plugin.getExecutions())
        .singleElement()
        .satisfies(
            execution -> {
              assertThat(execution.getId()).isEqualTo("update-pom");
              assertThat(execution.getGoals()).containsExactly("update-pom");
            });
  }

  @Test
  void skipDoesNothing() throws Exception {
    Path pomFile = writePom(REVISION_POM);
    MavenProject project = project(pomFile, model("1.2.3", null, withGitverPlugin()));

    mojo(project, true).execute();

    assertThat(tempDir.resolve(GITVER_POM_XML_PATH)).doesNotExist();
    assertThat(project.getFile()).isEqualTo(pomFile.toFile());
    assertThat(pomFile).hasContent(REVISION_POM);
    assertThat(project.getModel().getBuild().getPluginsAsMap()).containsKey(gitverKey());
  }

  @Test
  void revisionVersionWritesVersionedPom() throws Exception {
    Path pomFile = writePom(REVISION_POM);
    MavenProject project = project(pomFile, model("1.2.3", null, withGitverPlugin()));
    project.setOriginalModel(model(null, null, withGitverPlugin()));

    mojo(project, false).execute();

    Path versionedPom = tempDir.resolve(GITVER_POM_XML_PATH);
    assertThat(versionedPom).isRegularFile();
    Model written = MavenUtil.readModel(versionedPom);
    assertThat(written.getVersion()).isEqualTo("1.2.3");
    assertThat(written.getProperties()).doesNotContainKey("revision");
    assertThat(project.getFile()).isEqualTo(versionedPom.toFile());
    assertThat(pomFile).hasContent(REVISION_POM);
  }

  @Test
  void parentRevisionUsesParentVersion() throws Exception {
    Path pomFile = writePom(PARENT_REVISION_POM);
    Parent parent = new Parent();
    parent.setGroupId("test.group");
    parent.setArtifactId("parent");
    parent.setVersion("2.0.1");
    MavenProject project = project(pomFile, model("9.9.9", parent, null));

    mojo(project, false).execute();

    Path versionedPom = tempDir.resolve(GITVER_POM_XML_PATH);
    assertThat(versionedPom).isRegularFile();
    Model written = MavenUtil.readModel(versionedPom);
    assertThat(written.getParent().getVersion()).isEqualTo("2.0.1");
    assertThat(project.getFile()).isEqualTo(versionedPom.toFile());
  }

  @Test
  void pomWithoutRevisionIsUnchanged() throws Exception {
    Path pomFile = writePom(FIXED_VERSION_POM);
    MavenProject project = project(pomFile, model("1.0.0", null, withGitverPlugin()));

    mojo(project, false).execute();

    assertThat(tempDir.resolve(GITVER_POM_XML_PATH)).doesNotExist();
    assertThat(project.getFile()).isEqualTo(pomFile.toFile());
    assertThat(pomFile).hasContent(FIXED_VERSION_POM);
    assertThat(project.getModel().getBuild().getPluginsAsMap()).containsKey(gitverKey());
  }

  @Test
  void nullBuildsDoNotFail() throws Exception {
    Path pomFile = writePom(REVISION_POM);
    MavenProject project = project(pomFile, model("1.2.3", null, null));

    assertThatCode(() -> mojo(project, false).execute()).doesNotThrowAnyException();

    assertThat(project.getModel().getBuild()).isNull();
    assertThat(project.getOriginalModel().getBuild()).isNull();
    assertThat(project.getFile()).isEqualTo(tempDir.resolve(GITVER_POM_XML_PATH).toFile());
  }

  private Path writePom(String content) throws Exception {
    Path pomFile = tempDir.resolve("pom.xml");
    Files.writeString(pomFile, content);
    return pomFile;
  }

  private static String gitverKey() {
    return MavenUtil.gitverCoords().getProjectId();
  }

  private static Build withGitverPlugin() {
    Build build = new Build();
    build.addPlugin(UpdatePomMojo.asPluginWithExecution());
    return build;
  }

  private static Model model(
      @Nullable String version, @Nullable Parent parent, @Nullable Build build) {
    Model model = new Model();
    model.setModelVersion("4.0.0");
    model.setGroupId("test.group");
    model.setArtifactId("project");
    model.setVersion(version);
    model.setParent(parent);
    model.setBuild(build);
    return model;
  }

  private static MavenProject project(Path pomFile, Model model) {
    MavenProject project = new MavenProject(model);
    project.setFile(pomFile.toFile());
    project.setOriginalModel(model(null, null, null));
    return project;
  }

  private static UpdatePomMojo mojo(MavenProject project, boolean skip) throws Exception {
    UpdatePomMojo mojo = new UpdatePomMojo();
    setField(mojo, "modelLocator", new DefaultModelLocator());
    setField(mojo, "skip", skip);
    setField(mojo, "project", project);
    return mojo;
  }

  private static void setField(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }
}
