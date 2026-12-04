package lol.wud.gitver.git;

import static lol.wud.gitver.git.GitDescription.NO_COMMIT;
import static lol.wud.gitver.git.GitDescription.UNTAGGED;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lol.wud.gitver.maven.Constants;
import lol.wud.gitver.util.ExecTool;
import lol.wud.gitver.util.ExecTool.Result;
import lol.wud.gitver.util.GitverException;
import lol.wud.gitver.util.StringUtil;
import lombok.Builder.Default;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;

@Value
@EqualsAndHashCode(callSuper = false)
@lombok.Builder(toBuilder = true)
class DefaultGitSituation extends GitSituation {

    // <tag>-<distance>-g<abbreviated hash>, as printed by `git describe --long`
    private static final Pattern LONG_DESCRIPTION = Pattern.compile("(.+)-(\\d+)-g([0-9a-f]+)");

    // The extension's own output must not make the work tree dirty, even when it isn't git-ignored.
    private static final String EXCLUDE_GITVER_POMS = ":(exclude,glob)**/" + Constants.GITVER_POM_XML;

    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);

    Path root;

    @Nullable
    Map<String, String> environment;

    @Default
    Duration timeout = DEFAULT_TIMEOUT;

    @Override
    public boolean clean() {
        return invoke("status", "--porcelain", "--", ".", EXCLUDE_GITVER_POMS).isEmpty();
    }

    @Override
    public GitSituation cached() {
        return new CachingGitSituation(this);
    }

    @Override
    GitDescription gitDescription() {
        Optional<String> tagOverride = getGitTagOverride();
        if (tagOverride.isPresent()) {
            return new GitDescription(revParseHeadCommit(), tagOverride.get(), 0);
        }

        Result result = invokeWithResult("describe", "--tags", "--long", "--first-parent", "--abbrev=7", "HEAD");

        if (result.ok()) {
            Matcher match = LONG_DESCRIPTION.matcher(result.out());
            if (!match.matches()) {
                throw new GitverException(
                        "Unexpected `git describe` output in %s: '%s'".formatted(this.root(), result.out()));
            }
            return new GitDescription(match.group(3), match.group(1), Integer.parseInt(match.group(2)));
        }

        String stderr = result.err();
        if (stderr.contains("Not a valid object name HEAD")) {
            // No commits yet.
            return new GitDescription(NO_COMMIT, UNTAGGED, 0);
        } else if (stderr.contains("No names found") || stderr.contains("No tags can describe")) {
            // No tag is reachable: count the commits instead.
            return new GitDescription(revParseHeadCommit(), UNTAGGED, revListHeadCount());
        }

        throw new GitverException("`git describe` failed in %s: %s".formatted(this.root(), stderr));
    }

    private String revParseHeadCommit() {
        Result head = invokeWithResult("rev-parse", "--verify", "--quiet", "HEAD");
        return head.ok() ? head.out() : NO_COMMIT;
    }

    private int revListHeadCount() {
        Result head = invokeWithResult("rev-list", "--count", "--first-parent", "HEAD");
        return head.ok() ? Integer.parseInt(head.out()) : 0;
    }

    private Optional<String> getGitTagOverride() {
        Map<String, String> env = Optional.ofNullable(environment).orElseGet(System::getenv);
        return Optional.ofNullable(env.get("GIT_TAG")).map(StringUtil::emptyToNull);
    }

    private String invoke(String... args) {
        return ExecTool.invoke(root, environment, timeout, prependGit(args));
    }

    private Result invokeWithResult(String... args) {
        return ExecTool.invokeWithResult(root, environment, timeout, prependGit(args));
    }

    private static String[] prependGit(String[] args) {
        return Stream.concat(Stream.of("git"), Arrays.stream(args)).toArray(String[]::new);
    }
}
