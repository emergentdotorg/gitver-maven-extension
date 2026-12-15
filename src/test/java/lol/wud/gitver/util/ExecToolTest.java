package lol.wud.gitver.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import lol.wud.gitver.util.ExecTool.Result;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

class ExecToolTest {

  @TempDir Path tempDir;

  @Test
  void invoke_returnsTrimmedOutput() {
    assertThat(ExecTool.create(tempDir).invoke("sh", "-c", "echo '  hello  '")).isEqualTo("hello");
  }

  @Test
  void invokeWithResult_reportsFailure() {
    Result result = ExecTool.create(tempDir).invokeWithResult("sh", "-c", "echo oops >&2; exit 3");

    assertThat(result.ok()).isFalse();
    assertThat(result.exitcode()).isEqualTo(3);
    assertThat(result.err()).isEqualTo("oops");
  }

  @Test
  void invoke_failsOnNonZeroExit() {
    assertThatThrownBy(() -> ExecTool.create(tempDir).invoke("sh", "-c", "echo oops >&2; exit 3"))
        .isInstanceOf(GitverException.class)
        .hasMessageContaining("exit 3")
        .hasMessageContaining("oops");
  }

  @Test
  void invoke_reportsTimeout() {
    assertThatThrownBy(
            () ->
                ExecTool.create(tempDir)
                    .withEnvironment(null)
                    .withTimeout(Duration.ofMillis(100))
                    .invokeWithResult("sleep", "10"))
        .isInstanceOf(GitverException.class)
        .hasMessage(
            "`sleep 10` timed out after PT0.1S in %s", tempDir.toAbsolutePath().normalize());
  }

  @Test
  void invoke_reportsMissingExecutable() {
    assertThatThrownBy(() -> ExecTool.create(tempDir).invoke("no-such-executable-gitver"))
        .isInstanceOf(GitverException.class)
        .hasMessageContaining("Unable to run `no-such-executable-gitver`");
  }

  @Test
  @Timeout(30)
  void invoke_readsLargeOutputWhileCommonPoolSaturated() throws Exception {
    ForkJoinPool pool = ForkJoinPool.commonPool();
    int workers = Math.max(pool.getParallelism(), 1) + 1;
    CountDownLatch started = new CountDownLatch(workers);
    CountDownLatch release = new CountDownLatch(1);
    List<Runnable> blockers = new ArrayList<>();
    for (int i = 0; i < workers; i++) {
      blockers.add(
          () -> {
            started.countDown();
            try {
              release.await();
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
            }
          });
    }
    blockers.forEach(pool::execute);
    try {
      started.await(5, TimeUnit.SECONDS);

      String out =
          ExecTool.create(tempDir)
              .withEnvironment(null)
              .withTimeout(Duration.ofSeconds(10))
              .invoke("sh", "-c", "head -c 200000 /dev/zero | tr '\\0' 'x'");

      assertThat(out).hasSize(200000);
    } finally {
      release.countDown();
    }
  }
}
