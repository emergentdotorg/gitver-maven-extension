package lol.wud.gitver.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class GitverExceptionTest {

  @Test
  void ofWithoutArguments() {
    GitverException ex = GitverException.of("plain message");
    assertThat(ex).hasMessage("plain message").hasNoCause();
  }

  @Test
  void ofSubstitutesPlaceholders() {
    GitverException ex = GitverException.of("tag {} at {} commits", "v1.2.3", 4);
    assertThat(ex).hasMessage("tag v1.2.3 at 4 commits").hasNoCause();
  }

  @Test
  void ofLeavesUnmatchedPlaceholders() {
    GitverException ex = GitverException.of("{} and {}", "one");
    assertThat(ex).hasMessage("one and {}");
  }

  @Test
  void ofIgnoresExtraArguments() {
    GitverException ex = GitverException.of("only {}", "one", "two");
    assertThat(ex).hasMessage("only one").hasNoCause();
  }

  @Test
  void ofHonorsEscapedPlaceholder() {
    GitverException ex = GitverException.of("literal \\{} then {}", "x");
    assertThat(ex).hasMessage("literal {} then x");
  }

  @Test
  void ofUsesTrailingThrowableAsCause() {
    IOException cause = new IOException("boom");
    GitverException ex = GitverException.of("failed to read {}", "pom.xml", cause);
    assertThat(ex).hasMessage("failed to read pom.xml").hasCause(cause);
    assertThat(ex.getCause()).isSameAs(cause);
  }

  @Test
  void ofTrailingThrowableIsNotUsedAsPlaceholderValue() {
    IOException cause = new IOException("boom");
    GitverException ex = GitverException.of("failed {} {}", "here", cause);
    assertThat(ex).hasMessage("failed here {}");
    assertThat(ex.getCause()).isSameAs(cause);
  }

  @Test
  void ofWithOnlyThrowable() {
    IllegalStateException cause = new IllegalStateException("bad");
    GitverException ex = GitverException.of("something failed", cause);
    assertThat(ex).hasMessage("something failed");
    assertThat(ex.getCause()).isSameAs(cause);
  }

  @Test
  void messageConstructor() {
    GitverException ex = new GitverException("msg");
    assertThat(ex).hasMessage("msg").hasNoCause();
  }

  @Test
  void causeConstructor() {
    IOException cause = new IOException("io");
    GitverException ex = new GitverException(cause);
    assertThat(ex.getCause()).isSameAs(cause);
    assertThat(ex).hasMessage(cause.toString());
  }

  @Test
  void causeConstructorWithNull() {
    GitverException ex = new GitverException((Throwable) null);
    assertThat(ex.getCause()).isNull();
    assertThat(ex.getMessage()).isNull();
  }

  @Test
  void messageAndCauseConstructor() {
    IOException cause = new IOException("io");
    GitverException ex = new GitverException("msg", cause);
    assertThat(ex).hasMessage("msg");
    assertThat(ex.getCause()).isSameAs(cause);
  }

  @Test
  void isRuntimeException() {
    assertThat(new GitverException("msg")).isInstanceOf(RuntimeException.class);
  }
}
