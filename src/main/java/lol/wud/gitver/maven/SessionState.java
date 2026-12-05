package lol.wud.gitver.maven;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lol.wud.gitver.util.VersionFormatter;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.apache.maven.model.Model;

@Slf4j
class SessionState {

  @Getter private final GitverSession session;

  private boolean contextResolved;

  @Getter private Optional<GitverContext> context = Optional.empty();

  @Getter private final Map<Path, Model> versionedModels = new ConcurrentHashMap<>();

  public SessionState(GitverSession session) {
    this.session = session;
  }

  public synchronized Optional<GitverContext> context(Model projectModel) {
    if (!contextResolved) {
      context = createContext(projectModel);
      context
          .map(GitverContext::gitSituation)
          .map(VersionFormatter::new)
          .flatMap(VersionFormatter::formatVersion)
          .ifPresent(session::setDefaultRevision);
      contextResolved = true;
    }
    return context;
  }

  private Optional<GitverContext> createContext(Model projectModel) {
    logBanner();
    if (!projectModel.getPomFile().isFile()) {
      return Optional.empty();
    }
    return new GitverContextFactory(session).create(projectModel);
  }

  private static void logBanner() {
    log.info(MavenUtil.extension(MavenUtil.gitverCoords()));
  }
}
