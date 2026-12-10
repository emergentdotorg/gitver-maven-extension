package lol.wud.gitver.git;

import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import lol.wud.gitver.util.ExecTool;
import lol.wud.gitver.util.ExecTool.Result;
import lol.wud.gitver.util.GitverException;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.With;
import lombok.experimental.Delegate;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

@Slf4j
public abstract class GitSituation {

  public static final String GITVER_POM_XML_PATH = "target/.gitver-pom.xml";

  public static Optional<GitSituation> create(Path path) {
    return factory().create(path);
  }

  public static Optional<GitSituation> create(
      Path path, @Nullable Map<String, String> environment) {
    return factory().withEnvironment(environment).create(path);
  }

  public static Factory factory() {
    return new Factory();
  }

  public abstract Path root();

  public abstract boolean clean();

  public abstract GitSituation cached();

  @Delegate(types = SimpleDescription.class)
  abstract GitDescription gitDescription();

  public String description() {
    return gitDescription().asString();
  }

  public Optional<String> revision() {
    if (untagged()) {
      return Optional.empty();
    }

    VersionTag tag =
        VersionTag.parse(tag())
            .orElseThrow(() -> GitverException.of("Not a version tag: {}", tag()));

    boolean dirty = !clean();
    if (distance() == 0) {
      StringBuilder sb = new StringBuilder(tag.version());
      if (dirty) {
        sb.append(".dirty");
      }
      return Optional.of(sb.toString());
    }

    // A pre-release precedes its release, so snapshots after it still lead up to that release.
    BigInteger major = tag.major();
    BigInteger minor = tag.minor();
    BigInteger patch = tag.patch();
    if (!tag.isPrerelease()) {
      if (minor == null) {
        major = major.add(BigInteger.ONE);
      } else if (patch == null) {
        minor = minor.add(BigInteger.ONE);
      } else {
        patch = patch.add(BigInteger.ONE);
      }
    }
    StringBuilder sb = new StringBuilder();
    sb.append(major);
    if (minor != null) {
      sb.append('.').append(minor);
    }
    if (patch != null) {
      sb.append('.').append(patch);
    }
    return Optional.of(sb.append("-SNAPSHOT").toString());
  }

  @AllArgsConstructor(access = AccessLevel.PRIVATE)
  public static final class Factory {

    @With @Nullable private final Map<String, String> environment;

    public Factory() {
      this(null);
    }

    public Optional<GitSituation> create(Path path) {
      return findGitRoot(path)
          .map(root -> DefaultGitSituation.builder().environment(environment).root(root).build())
          .map(GitSituation::cached);
    }

    private Optional<Path> findGitRoot(Path path) {
      Path directory = path.toAbsolutePath().normalize();
      while (directory != null && !Files.isDirectory(directory)) {
        directory = directory.getParent();
      }
      if (directory == null) {
        return Optional.empty();
      }

      Result toplevel =
          ExecTool.invokeWithResult(
              directory,
              environment,
              DefaultGitSituation.DEFAULT_TIMEOUT,
              "git",
              "rev-parse",
              "--show-toplevel");
      if (toplevel.ok()) {
        return Optional.of(Path.of(toplevel.out()));
      }
      if (toplevel.err().contains("dubious ownership")) {
        throw new GitverException(
            "git refuses to read %s: %s".formatted(directory, toplevel.err()));
      }
      log.debug("not in a git work tree: {} - {}", directory, toplevel.err());
      return Optional.empty();
    }
  }
}
