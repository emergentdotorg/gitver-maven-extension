package lol.wud.gitver.git;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import lol.wud.gitver.util.ExecTool;
import lol.wud.gitver.util.ExecTool.Result;
import lol.wud.gitver.util.GitverException;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public class GitUtil {

    public static Optional<Path> findGitRoot(Path path) {
        Path directory = path.toAbsolutePath().normalize();
        while (directory != null && !Files.isDirectory(directory)) {
            directory = directory.getParent();
        }
        if (directory == null) {
            log.debug("not in a git work tree: {}", path);
            return Optional.empty();
        }

        Result toplevel = ExecTool.invokeWithResult(directory, "git", "rev-parse", "--show-toplevel");
        if (toplevel.ok()) {
            return Optional.of(Path.of(toplevel.out()));
        }
        if (toplevel.err().contains("dubious ownership")) {
            // Silently skipping versioning here would hide a fixable configuration problem.
            throw new GitverException("git refuses to read %s: %s".formatted(directory, toplevel.err()));
        }
        log.debug("not in a git work tree: {} - {}", directory, toplevel.err());
        return Optional.empty();
    }
}
