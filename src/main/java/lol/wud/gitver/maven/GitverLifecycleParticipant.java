package lol.wud.gitver.maven;

import javax.inject.Named;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import org.apache.maven.AbstractMavenLifecycleParticipant;
import org.apache.maven.execution.MavenSession;

@Slf4j
@Singleton
@Named("gitver-extension")
public class GitverLifecycleParticipant extends AbstractMavenLifecycleParticipant {

  @Override
  public void afterSessionStart(MavenSession mavenSession) {
    log.info(MavenUtil.extension(MavenUtil.gitverCoords()));
    GitverSession gitverSession = GitverSession.from(mavenSession);
    gitverSession.setDefaultRevision(() -> gitverSession.revision().orElse("0.0.1-SNAPSHOT"));
  }
}
