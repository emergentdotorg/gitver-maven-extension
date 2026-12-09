package lol.wud.gitver.maven;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import lol.wud.gitver.TestGit;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GitverLifecycleParticipantTest {

  @TempDir Path tempDir;

  private final GitverLifecycleParticipant participant = new GitverLifecycleParticipant();

  @Test
  void setsRevisionFromGit() throws Exception {
    repoWithMvnDirectory().tag("v1.2.3");
    MavenExecutionRequest request = request();

    participant.afterSessionStart(session(request));

    assertThat(request.getUserProperties().getProperty(Constants.REVISION)).isEqualTo("1.2.3");
  }

  @Test
  void keepsExistingRevisionUserProperty() throws Exception {
    repoWithMvnDirectory().tag("v1.2.3");
    MavenExecutionRequest request = request();
    request.getUserProperties().setProperty(Constants.REVISION, "9.9.9");

    participant.afterSessionStart(session(request));

    assertThat(request.getUserProperties().getProperty(Constants.REVISION)).isEqualTo("9.9.9");
  }

  @Test
  void keepsExistingRevisionSystemProperty() throws Exception {
    repoWithMvnDirectory().tag("v1.2.3");
    MavenExecutionRequest request = request();
    request.getSystemProperties().setProperty(Constants.REVISION, "9.9.9");

    participant.afterSessionStart(session(request));

    assertThat(request.getUserProperties()).doesNotContainKey(Constants.REVISION);
    assertThat(request.getSystemProperties().getProperty(Constants.REVISION)).isEqualTo("9.9.9");
  }

  @Test
  void fallsBackToDefaultWithoutGitVersion() throws Exception {
    repoWithMvnDirectory();
    MavenExecutionRequest request = request();

    participant.afterSessionStart(session(request));

    assertThat(request.getUserProperties().getProperty(Constants.REVISION))
        .isEqualTo("0.0.1-SNAPSHOT");
  }

  @Test
  void fallsBackToDefaultOutsideRepository() {
    MavenExecutionRequest request = request();

    participant.afterSessionStart(session(request));

    assertThat(request.getUserProperties().getProperty(Constants.REVISION))
        .isEqualTo("0.0.1-SNAPSHOT");
  }

  private TestGit repoWithMvnDirectory() throws Exception {
    TestGit git = TestGit.init(tempDir);
    Files.writeString(
        Files.createDirectories(tempDir.resolve(".mvn")).resolve("maven.config"), "-B\n");
    git.addAll();
    return git.commit("init");
  }

  private MavenExecutionRequest request() {
    MavenExecutionRequest request = new DefaultMavenExecutionRequest();
    request.setBaseDirectory(tempDir.toFile());
    return request;
  }

  private static MavenSession session(MavenExecutionRequest request) {
    MavenSession session = mock(MavenSession.class);
    when(session.getRequest()).thenReturn(request);
    return session;
  }
}
