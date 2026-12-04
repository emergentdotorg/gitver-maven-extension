package lol.wud.gitver.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.time.Duration;
import lol.wud.gitver.util.ExecTool.Result;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExecToolTest {

  @TempDir Path tempDir;

  @Test
  void invoke_returnsTrimmedOutput() {
    assertThat(ExecTool.invoke(tempDir, "sh", "-c", "echo '  hello  '")).isEqualTo("hello");
  }

  @Test
  void invokeWithResult_reportsFailure() {
    Result result = ExecTool.invokeWithResult(tempDir, "sh", "-c", "echo oops >&2; exit 3");

    assertThat(result.ok()).isFalse();
    assertThat(result.exitcode()).isEqualTo(3);
    assertThat(result.err()).isEqualTo("oops");
  }

  @Test
  void invoke_failsOnNonZeroExit() {
    assertThatThrownBy(() -> ExecTool.invoke(tempDir, "sh", "-c", "echo oops >&2; exit 3"))
        .isInstanceOf(GitverException.class)
        .hasMessageContaining("exit 3")
        .hasMessageContaining("oops");
  }

  @Test
  void invoke_reportsTimeout() {
    assertThatThrownBy(
            () -> ExecTool.invokeWithResult(tempDir, null, Duration.ofMillis(100), "sleep", "10"))
        .isInstanceOf(GitverException.class)
        .hasMessage(
            "`sleep 10` timed out after PT0.1S in %s", tempDir.toAbsolutePath().normalize());
  }

  @Test
  void invoke_reportsMissingExecutable() {
    assertThatThrownBy(() -> ExecTool.invoke(tempDir, "no-such-executable-gitver"))
        .isInstanceOf(GitverException.class)
        .hasMessageContaining("Unable to run `no-such-executable-gitver`");
  }
}
