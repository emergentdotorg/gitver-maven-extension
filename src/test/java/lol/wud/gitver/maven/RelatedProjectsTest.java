package lol.wud.gitver.maven;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RelatedProjectsTest {

  @TempDir Path tempDir;

  private Path repo;

  @BeforeEach
  void setUp() throws Exception {
    repo = Files.createDirectories(tempDir.resolve("repo"));
    Files.createDirectories(repo.resolve(".mvn"));

    pom(tempDir.resolve("outer"), "outer", null, "");
    pom(
        repo,
        "root",
        parent("outer", "../outer"),
        """
        <modules><module>api</module></modules>
        <profiles>
          <profile>
            <id>extra</id>
            <modules><module>extra/pom.xml</module></modules>
          </profile>
        </profiles>
        """);
    pom(repo.resolve("api"), "api", parent("root", null), "");
    pom(repo.resolve("extra"), "extra", parent("root", null), "");
    pom(repo.resolve("unlisted"), "unlisted", parent("root", null), "");
  }

  @Test
  void fromRoot_collectsModulesIncludingProfileModules() {
    assertThat(artifactIds(repo)).containsExactly("api", "extra", "root");
  }

  @Test
  void fromModule_collectsParentAndSiblings() {
    assertThat(artifactIds(repo.resolve("api"))).containsExactly("api", "extra", "root");
  }

  @Test
  void parentOutsideTheRepositoryIsNotRelated() {
    assertThat(artifactIds(repo)).doesNotContain("outer");
  }

  @Test
  void parentThatDoesNotListTheModuleIsStillRelated() {
    assertThat(artifactIds(repo.resolve("unlisted"))).containsExactly("api", "extra", "root", "unlisted");
  }

  @Test
  void pomAtRelativePathWithOtherCoordsIsNotTheParent() throws Exception {
    pom(repo.resolve("foreign"), "foreign", parent("elsewhere", null), "");

    assertThat(artifactIds(repo.resolve("foreign"))).containsExactly("foreign");
  }

  @Test
  void enclosingPomListingTheModuleIsRelated() throws Exception {
    // relativePath is empty, so only the directory hierarchy connects the module to its parent
    pom(repo.resolve("api"), "api", parent("root", ""), "");

    assertThat(artifactIds(repo.resolve("api"))).containsExactly("api", "extra", "root");
  }

  private Iterable<String> artifactIds(Path projectDir) {
    RelatedProjects related =
        RelatedProjects.create(
            repo, repo, MavenUtil.readModel(projectDir.resolve(Constants.POM_XML)));
    return related.coords().stream().map(Coords::artifactId).toList();
  }

  private static String parent(String artifactId, @Nullable String path) {
    String relativePath = path == null ? "" : "<relativePath>" + path + "</relativePath>";
    return """
        <parent>
          <groupId>test.group</groupId>
          <artifactId>%s</artifactId>
          <version>${revision}</version>
          %s
        </parent>
        """
        .formatted(artifactId, relativePath);
  }

  private static void pom(
      Path dir, String artifactId, @Nullable String parent, String body)
      throws Exception {
    Files.createDirectories(dir);
    String project =
        """
        <project>
          <modelVersion>4.0.0</modelVersion>
          %s
          <groupId>test.group</groupId>
          <artifactId>%s</artifactId>
          <version>${revision}</version>
          <packaging>pom</packaging>
          %s
        </project>
        """
            .formatted(parent == null ? "" : parent, artifactId, body);
    Files.writeString(dir.resolve(Constants.POM_XML), project);
  }
}
