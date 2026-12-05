package lol.wud.gitver.git;

import java.io.File;
import java.math.BigInteger;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import lol.wud.gitver.maven.GitverSession;
import lol.wud.gitver.util.GitverException;
import lol.wud.gitver.util.VersionTag;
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

  public Optional<String> formatVersion() {
    if (untagged()) {
      return Optional.empty();
    }

    VersionTag tag =
        VersionTag.parse(tag())
            .orElseThrow(() -> GitverException.of("Not a version tag: {}", tag()));

    boolean dirty = !clean();
    if (!dirty && distance() == 0) {
      return Optional.of(tag.version());
    }

    // A pre-release precedes its release, so snapshots after it still lead up to that release.
    BigInteger minor = tag.minor();
    BigInteger patch = tag.patch();
    if (!tag.isPrerelease()) {
      if (minor == null) {
        minor = BigInteger.ONE;
      } else if (patch == null) {
        patch = BigInteger.ONE;
      } else {
        patch = patch.add(BigInteger.ONE);
      }
    }
    StringBuilder sb = new StringBuilder();
    sb.append(tag.major());
    if (minor != null) {
      sb.append('.').append(minor);
    }
    if (patch != null) {
      sb.append('.').append(patch);
    }
    if (dirty) {
      sb.append(".dirty");
    }
    return Optional.of(sb.append("-SNAPSHOT").toString());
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
