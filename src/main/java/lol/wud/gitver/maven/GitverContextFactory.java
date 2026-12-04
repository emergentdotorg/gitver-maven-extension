package lol.wud.gitver.maven;

import java.io.File;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import lol.wud.gitver.git.GitSituation;
import lombok.extern.slf4j.Slf4j;
import org.apache.maven.model.Model;
import org.apache.maven.shared.utils.logging.MessageUtils;

@Slf4j
final class GitverContextFactory {

    private final GitverSession session;

    GitverContextFactory(GitverSession session) {
        this.session = session;
    }

    @SuppressWarnings("deprecation")
    Optional<GitverContext> create(Model projectModel) {
        File pomFile = projectModel.getPomFile();
        log.debug("pom file: {}", pomFile);
        Path mvnDirectory = MavenUtil.findMvnDirectory(pomFile);
        log.debug(".mvn directory: {}", mvnDirectory);
        Path mvnRoot = Objects.requireNonNull(mvnDirectory.getParent());

        if (isDisabled()) {
            return Optional.empty();
        }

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
        boolean disabled = Boolean.parseBoolean(System.getenv("GITVER_DISABLE"));
        if (disabled) {
            log.info("skip - versioning is disabled by command option");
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
