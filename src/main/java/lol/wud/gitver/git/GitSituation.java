package lol.wud.gitver.git;

import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import lol.wud.gitver.maven.GitverSession;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.With;
import lombok.experimental.Delegate;
import org.jspecify.annotations.Nullable;

public abstract class GitSituation {

  public static Factory factory(GitverSession session) {
    return new Factory(session.situations());
  }

  public abstract Path root();

  public abstract boolean clean();

  public abstract GitSituation cached();

  @Delegate(types = SimpleDescription.class)
  abstract GitDescription gitDescription();

  public String description() {
    return gitDescription().asString();
  }

  @AllArgsConstructor(access = AccessLevel.PRIVATE)
  public static final class Factory {

    private final Map<Path, GitSituation> cache;

    @With @Nullable private final Map<String, String> environment;

    public Factory(Map<Path, GitSituation> cache) {
      this(cache, null);
    }

    public Optional<GitSituation> create(File pomFile) {
      return create(pomFile.toPath());
    }

    public Optional<GitSituation> create(Path path) {
      DefaultGitSituation.Builder builder = DefaultGitSituation.builder().environment(environment);
      Function<Path, GitSituation> factory = root -> builder.root(root).build();
      return GitUtil.findGitRoot(path)
          .map(found -> cache.computeIfAbsent(found, factory))
          .map(GitSituation::cached);
    }
  }
}
