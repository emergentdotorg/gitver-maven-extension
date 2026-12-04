package lol.wud.gitver.maven;

import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lol.wud.gitver.git.GitSituation;
import lombok.extern.slf4j.Slf4j;
import org.apache.maven.model.Model;
import org.apache.maven.shared.utils.logging.MessageUtils;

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

  @SuppressWarnings("deprecation")
  Optional<GitverContext> create(Model projectModel) {
    if (isDisabled()) {
      return Optional.empty();
    }

    File pomFile = projectModel.getPomFile();
    log.debug("pom file: {}", pomFile);
    Path mvnDirectory = MavenUtil.findMvnDirectory(pomFile);
    log.debug(".mvn directory: {}", mvnDirectory);
    Path mvnRoot = Objects.requireNonNull(mvnDirectory.getParent());

    Optional<GitSituation> gitSituation = GitSituation.factory(session).create(pomFile);
    if (gitSituation.isEmpty()) {
      log.warn("skip - project is not part of a git repository");
      return Optional.empty();
    }
    GitSituation situation = gitSituation.get();
    logSituation(situation);
    RelatedProjects related = RelatedProjects.create(situation.root(), mvnRoot, projectModel);
    if (log.isDebugEnabled()) {
      log.debug(MessageUtils.buffer().strong("related projects:").build());
      related.coords().forEach(gav -> log.debug("  {}", gav));
    }

    log.info("");
    return Optional.of(GitverContext.from(situation, related, session));
  }

  private boolean isDisabled() {
    boolean disabled = Boolean.parseBoolean(environment.get("GITVER_DISABLE"));
    if (disabled) {
      log.info("skip - versioning is disabled by GITVER_DISABLE");
    }
    return disabled;
  }

  private static void logSituation(GitSituation gitSituation) {
    if (log.isDebugEnabled()) {
      log.debug("git situation:");
      log.debug("  root: {}", gitSituation.root());
      log.debug("  clean: {}", gitSituation.clean());
      log.debug("  description: {}", gitSituation.description());
    }
  }
}
