package lol.wud.gitver.util;

import static java.util.regex.Pattern.DOTALL;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lombok.experimental.UtilityClass;
import org.jspecify.annotations.Nullable;

@UtilityClass
public class ExecTool {

  private static final Duration DEFAULT_TIMEOUT = Duration.ofDays(1);

  public static String invoke(Path directory, String... args) {
    return invoke(directory, null, null, args);
  }

  public static String invoke(
      Path directory,
      @Nullable Map<String, String> environment,
      @Nullable Duration timeout,
      String... args) {
    Result result = invokeWithResult(directory, environment, timeout, args);
    result.assertNormalExitValue();
    return result.normalize().out();
  }

  public static Result invokeWithResult(Path directory, String... args) {
    return invokeWithResult(directory, null, null, args);
  }

  public static Result invokeWithResult(
      Path cwd,
      @Nullable Map<String, String> environment,
      @Nullable Duration timeout,
      String... args) {
    Path directory = cwd.toAbsolutePath().normalize();
    Process proc = createProcess(directory, environment, args);
    // Dedicated threads: blocking reads must not depend on the shared common pool.
    CompletableFuture<String> out = read(proc.getInputStream(), "stdout");
    CompletableFuture<String> err = read(proc.getErrorStream(), "stderr");
    Duration limit = Optional.ofNullable(timeout).orElse(DEFAULT_TIMEOUT);
    try {
      proc.getOutputStream().close();
      if (!proc.waitFor(limit.toMillis(), TimeUnit.MILLISECONDS)) {
        throw new GitverException(
            "`%s` timed out after %s in %s".formatted(describe(args), limit, directory));
      }
      return new Result(directory, proc.exitValue(), out.get(), err.get(), args).normalize();
    } catch (GitverException e) {
      proc.destroyForcibly();
      throw e;
    } catch (InterruptedException e) {
      proc.destroyForcibly();
      Thread.currentThread().interrupt();
      throw new GitverException("Interrupted while running `%s`".formatted(describe(args)), e);
    } catch (Exception e) {
      proc.destroyForcibly();
      throw new GitverException(
          "Failed running `%s` in %s".formatted(describe(args), directory), e);
    }
  }

  private static Process createProcess(
      Path directory, @Nullable Map<String, String> environment, String[] args) {
    try {
      ProcessBuilder builder = new ProcessBuilder(args).directory(directory.toFile());
      if (environment != null) {
        Map<String, String> env = builder.environment();
        if (!Objects.equals(environment, env)) {
          env.clear();
          env.putAll(environment);
        }
      }
      return builder.start();
    } catch (IOException e) {
      throw new GitverException(
          "Unable to run `%s` in %s: %s".formatted(describe(args), directory, e), e);
    }
  }

  private static CompletableFuture<String> read(InputStream stream, @Nullable String name) {
    String label = Optional.ofNullable(name).orElse("output");
    Executor executor =
        task -> {
          Thread thread = new Thread(task, "gitver-exec-" + label);
          thread.setDaemon(true);
          thread.start();
        };
    return CompletableFuture.supplyAsync(
        () -> {
          try (stream) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
          } catch (IOException e) {
            throw GitverException.of("Unable to read process {}", label, e);
          }
        },
        executor);
  }

  private static String describe(String... command) {
    return String.join(" ", command);
  }

  public record Result(List<String> command, Path directory, int exitcode, String out, String err) {

    private static final Pattern UNTRIMMED_PATTERN = Pattern.compile("^\\s+.*|.*\\s+$", DOTALL);
    private static final Predicate<String> UNTRIMMED_PREDICATE =
        UNTRIMMED_PATTERN.asMatchPredicate();

    public Result(Path directory, int exitcode, String out, String err, String... args) {
      this(Arrays.asList(args), directory, exitcode, out, err);
    }

    public Result {
      command = List.copyOf(command);
    }

    public boolean ok() {
      return exitcode == 0;
    }

    public void assertNormalExitValue() {
      if (!ok()) {
        throw GitverException.of(
            "Command `{}` failed in {} (exit {}): {}",
            String.join(" ", command),
            directory,
            exitcode,
            err);
      }
    }

    public Result normalize() {
      if (Stream.of(out, err).noneMatch(UNTRIMMED_PREDICATE)) {
        return this;
      }
      return new Result(command, directory, exitcode, out.trim(), err.trim());
    }
  }
}
