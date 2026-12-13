package lol.wud.gitver.maven;

import static lol.wud.gitver.maven.Constants.REVISION;
import static lombok.AccessLevel.PRIVATE;

import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Supplier;
import java.util.stream.Stream;
import lol.wud.gitver.git.GitSituation;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.project.MavenProject;

@Slf4j
public class GitverSession {

  @Getter private final MavenExecutionRequest request;

  @Getter(value = PRIVATE, lazy = true)
  private final Optional<GitSituation> gitSituation =
      gitSituation(baseDirectory(request()), System.getenv());

  GitverSession(MavenExecutionRequest request) {
    this.request = request;
  }

  public static GitverSession from(MavenSession mavenSession) {
    return from(mavenSession.getRequest());
  }

  public static GitverSession from(MavenExecutionRequest request) {
    return new GitverSession(request);
  }

  private static Optional<Path> baseDirectory(MavenExecutionRequest request) {
    return Optional.ofNullable(request.getBaseDirectory())
        .map(Path::of)
        .or(
            () ->
                Optional.ofNullable(request.getProjectBuildingRequest().getProject())
                    .map(MavenProject::getBasedir)
                    .map(File::toPath));
  }

  public void setDefaultRevision(Supplier<String> revision) {
    Properties userProps = getUserProperties();
    if (Stream.of(userProps, getSystemProperties()).noneMatch(p -> p.containsKey(REVISION))) {
      userProps.put(REVISION, revision.get());
    }
  }

  public Properties getUserProperties() {
    return request.getUserProperties();
  }

  public Properties getSystemProperties() {
    return request.getSystemProperties();
  }

  public Optional<String> revision() {
    return gitSituation().flatMap(GitSituation::revision);
  }

  static Optional<GitSituation> gitSituation(Optional<Path> baseDir, Map<String, String> env) {
    if (Boolean.parseBoolean(env.get("GITVER_DISABLE"))) {
      log.info("skip - versioning is disabled by GITVER_DISABLE");
      return Optional.empty();
    }
    Optional<Path> mvnRoot = baseDir.flatMap(MavenUtil::findMvnDirectory);
    Optional<GitSituation> situation =
        mvnRoot
            .flatMap(root -> GitSituation.factory().withEnvironment(env).create(root))
            .map(GitSituation::cached);
    if (mvnRoot.isPresent() && situation.isEmpty()) {
      log.warn("skip - project is not part of a git repository");
    }
    return situation;
  }
}
