package lol.wud.gitver.maven;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import lol.wud.gitver.TestGit;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.model.Model;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GitverContextFactoryTest {

  @TempDir Path tempDir;

  private Model model;

  @BeforeEach
  void setUp() throws Exception {
    Files.createDirectories(tempDir.resolve(".mvn"));
    Path pom = tempDir.resolve(Constants.POM_XML);
    Files.writeString(
        pom,
        """
        <project>
          <modelVersion>4.0.0</modelVersion>
          <groupId>test.group</groupId>
          <artifactId>project</artifactId>
          <version>${revision}</version>
        </project>
        """);
    TestGit git = TestGit.init(tempDir);
    git.addAll();
    git.commit("init");
    model = MavenUtil.readModel(pom);
  }

  @Test
  void createsContextInRepository() {
    assertThat(create(Map.of())).isTrue();
  }

  @Test
  void disabledByEnvironment() {
    assertThat(create(Map.of("GITVER_DISABLE", "true"))).isFalse();
  }

  @Test
  void otherValuesDoNotDisable() {
    assertThat(create(Map.of("GITVER_DISABLE", "no"))).isTrue();
  }

  private boolean create(Map<String, String> environment) {
    GitverSession session = GitverSession.from(new DefaultMavenExecutionRequest());
    return new GitverContextFactory(session, environment).create(model).isPresent();
  }
}
