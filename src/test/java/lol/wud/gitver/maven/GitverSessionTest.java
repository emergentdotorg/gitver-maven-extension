package lol.wud.gitver.maven;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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

    assertThat(session.resolveRevision(root)).contains("1.0.0");
  }

  @Test
  void userPropertyWins() throws Exception {
    session.getUserProperties().setProperty(Constants.REVISION, "9.9.9");
    Model root = model(tempDir, "1.0.0", null);

    assertThat(session.resolveRevision(root)).contains("9.9.9");
  }

  @Test
  void systemPropertyWinsOverPom() throws Exception {
    session.getSystemProperties().setProperty(Constants.REVISION, "8.8.8");
    Model root = model(tempDir, "1.0.0", null);

    assertThat(session.resolveRevision(root)).contains("8.8.8");
  }

  @Test
  void setDefaultRevision_doesNotOverrideExplicitProperty() {
    session.getUserProperties().setProperty(Constants.REVISION, "9.9.9");
    session.setDefaultRevision("1.2.3");

    assertThat(session.getUserProperties().getProperty(Constants.REVISION)).isEqualTo("9.9.9");
  }

  @Test
  void inheritsFromParentsSeenEarlier() throws Exception {
    Model root = model(tempDir, "1.0.0", null);
    Model middle = model(tempDir.resolve("middle"), null, null);
    Model leaf = model(tempDir.resolve("middle/leaf"), null, null);
    session.resolveRevision(root);
    session.resolveRevision(middle);

    assertThat(session.resolveRevision(leaf)).contains("1.0.0");
  }

  @Test
  void ownPropertyOverridesParent() throws Exception {
    Model root = model(tempDir, "1.0.0", null);
    Model module = model(tempDir.resolve("module"), "2.0.0", null);
    session.resolveRevision(root);

    assertThat(session.resolveRevision(module)).contains("2.0.0");
  }

  @Test
  void followsRelativePathToDirectory() throws Exception {
    Model root = model(tempDir.resolve("parent"), "1.0.0", null);
    Model module = model(tempDir.resolve("module"), null, "../parent");
    session.resolveRevision(root);

    assertThat(session.resolveRevision(module)).contains("1.0.0");
  }

  @Test
  void followsRelativePathToPomFile() throws Exception {
    Model root = model(tempDir.resolve("parent"), "1.0.0", null);
    Model module = model(tempDir.resolve("module"), null, "../parent/pom.xml");
    session.resolveRevision(root);

    assertThat(session.resolveRevision(module)).contains("1.0.0");
  }

  @Test
  void emptyRelativePathStopsInheritance() throws Exception {
    Model root = model(tempDir, "1.0.0", null);
    Model module = model(tempDir.resolve("module"), null, "");
    session.resolveRevision(root);

    assertThat(session.resolveRevision(module)).isEmpty();
  }

  @Test
  void parentNotSeenYet() throws Exception {
    Model module = model(tempDir.resolve("module"), null, null);

    assertThat(session.resolveRevision(module)).isEmpty();
  }

  private static Model model(Path dir, @Nullable String revision, @Nullable String relativePath)
      throws IOException {
    Files.createDirectories(dir);
    Model model = new Model();
    model.setArtifactId(dir.getFileName().toString());
    model.setVersion(Constants.REVISION_PLACEHOLDER);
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
