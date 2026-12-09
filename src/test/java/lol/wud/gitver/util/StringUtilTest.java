package lol.wud.gitver.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class StringUtilTest {

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {" ", "\t\n"})
  void emptyToNullReturnsNullForNullEmptyOrWhitespace(@Nullable String value) {
    assertThat(StringUtil.emptyToNull(value)).isNull();
  }

  @ParameterizedTest
  @ValueSource(strings = {"a", " a "})
  void emptyToNullKeepsNonBlank(String value) {
    assertThat(StringUtil.emptyToNull(value)).isSameAs(value);
  }

  @Test
  void repeat() {
    assertThat(StringUtil.repeat("ab", 3)).isEqualTo("ababab");
    assertThat(StringUtil.repeat("-", 1)).isEqualTo("-");
    assertThat(StringUtil.repeat("x", 0)).isEmpty();
    assertThat(StringUtil.repeat("", 5)).isEmpty();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {" ", "   ", "\t", "\n", " \t\r\n "})
  void blankValues(@Nullable String value) {
    assertThat(StringUtil.isBlank(value)).isTrue();
    assertThat(StringUtil.isNotBlank(value)).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"a", " a", "a ", " a b ", "\tx\n"})
  void nonBlankValues(String value) {
    assertThat(StringUtil.isBlank(value)).isFalse();
    assertThat(StringUtil.isNotBlank(value)).isTrue();
  }

  @ParameterizedTest
  @NullAndEmptySource
  void emptyValues(@Nullable String value) {
    assertThat(StringUtil.isEmpty(value)).isTrue();
    assertThat(StringUtil.isNotEmpty(value)).isFalse();
  }

  // maven-shared-utils trims before checking, so whitespace-only counts as empty
  @ParameterizedTest
  @ValueSource(strings = {" ", "\t\n"})
  void isEmptyTreatsWhitespaceOnlyAsEmpty(String value) {
    assertThat(StringUtil.isEmpty(value)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"a", " a "})
  void nonEmptyValues(String value) {
    assertThat(StringUtil.isEmpty(value)).isFalse();
    assertThat(StringUtil.isNotEmpty(value)).isTrue();
  }
}
