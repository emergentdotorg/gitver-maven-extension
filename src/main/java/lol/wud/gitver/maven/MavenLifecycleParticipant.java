package lol.wud.gitver.maven;

import static lol.wud.gitver.maven.Constants.REVISION;

import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.stream.Stream;
import javax.inject.Named;
import javax.inject.Singleton;
import lol.wud.gitver.git.GitSituation;
import lombok.extern.slf4j.Slf4j;
import org.apache.maven.AbstractMavenLifecycleParticipant;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.project.MavenProject;

@Slf4j
@Singleton
@Named("gitver-extension")
public class MavenLifecycleParticipant extends AbstractMavenLifecycleParticipant {

  @Override
  public void afterSessionStart(MavenSession session) {
    log.info(MavenUtil.extension(MavenUtil.gitverCoords()));
    MavenExecutionRequest request = session.getRequest();
    Properties userProps = request.getUserProperties();
    Properties sysProps = request.getSystemProperties();
    if (Stream.of(userProps, sysProps).noneMatch(p -> p.containsKey(REVISION))) {
      Optional<Path> basedir = baseDirectory(request);
      Optional<GitSituation> situation = basedir.flatMap(dir -> situation(dir, System.getenv()));
      String revision = situation.flatMap(GitSituation::revision).orElse("0.0.1-SNAPSHOT");
      userProps.put(REVISION, revision);
    }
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

  private static Optional<GitSituation> situation(Path baseDir, Map<String, String> env) {
    if (Boolean.parseBoolean(env.get("GITVER_DISABLE"))) {
      log.info("skip - versioning is disabled by GITVER_DISABLE");
      return Optional.empty();
    }
    Optional<Path> mvnRoot = MavenUtil.findMvnDirectory(baseDir);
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
