package lol.wud.gitver.maven;

import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lol.wud.gitver.git.GitSituation;
import lombok.extern.slf4j.Slf4j;
import org.apache.maven.model.Model;

@Slf4j
final class GitverContextFactory {

  private final GitverSession session;
  private final Map<String, String> environment;

  GitverContextFactory(GitverSession session) {
    this(session, System.getenv());
  }

  GitverContextFactory(GitverSession session, Map<String, String> environment) {
    this.session = session;
    this.environment = environment;
  }

  Optional<GitverContext> create(Model projectModel) {
    if (Boolean.parseBoolean(environment.get("GITVER_DISABLE"))) {
      logDisabled();
      return Optional.empty();
    }

    File pomFile = projectModel.getPomFile();
    Path mvnRoot = Objects.requireNonNull(MavenUtil.findMvnDirectory(pomFile).getParent());
    Optional<GitSituation> gitSituation = GitSituation.factory(session).create(pomFile);
    if (gitSituation.isEmpty()) {
      warnNoRepository();
      return Optional.empty();
    }

    GitSituation situation = gitSituation.get();
    RelatedProjects related = RelatedProjects.create(situation.root(), mvnRoot, projectModel);
    logContext(situation, related);
    return Optional.of(GitverContext.from(situation, related, session));
  }

  private static void logDisabled() {
    log.info("skip - versioning is disabled by GITVER_DISABLE");
  }

  private static void warnNoRepository() {
    log.warn("skip - project is not part of a git repository");
  }

  private static void logContext(GitSituation situation, RelatedProjects related) {
    if (log.isDebugEnabled()) {
      log.debug(
          "git root: {}, clean: {}, description: {}",
          situation.root(),
          situation.clean(),
          situation.description());
      log.debug("related projects: {}", related.coords());
    }
  }
}
