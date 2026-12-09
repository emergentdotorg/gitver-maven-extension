package lol.wud.gitver.git;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GitDescriptionTest {

  private static final String COMMIT = "0123456789abcdef0123456789abcdef01234567";

  @Test
  void untaggedForRootTag() {
    assertThat(new GitDescription(COMMIT, GitDescription.UNTAGGED, 3).untagged()).isTrue();
    assertThat(new GitDescription(COMMIT, "root", 0).untagged()).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"v1.2.3", "1.2.3", "Root", "root ", "roots", ""})
  void taggedForOtherTags(String tag) {
    assertThat(new GitDescription(COMMIT, tag, 0).untagged()).isFalse();
  }

  @Test
  void shortCommitTruncatesToSevenChars() {
    assertThat(new GitDescription(COMMIT, "v1.0.0", 0).shortCommit()).isEqualTo("0123456");
  }

  @Test
  void shortCommitOfNoCommitIsSevenZeros() {
    assertThat(
            new GitDescription(GitDescription.NO_COMMIT, GitDescription.UNTAGGED, 0).shortCommit())
        .isEqualTo("0000000");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "a", "abc", "abcdef", "abcdefg"})
  void shortCommitKeepsCommitsUpToSevenChars(String commit) {
    assertThat(new GitDescription(commit, "v1.0.0", 0).shortCommit()).isEqualTo(commit);
  }

  @Test
  void asStringFormatsTagDistanceAndShortCommit() {
    assertThat(new GitDescription(COMMIT, "v1.2.3", 5).asString()).isEqualTo("v1.2.3-5-g0123456");
  }

  @Test
  void asStringForUntaggedWithoutCommit() {
    assertThat(new GitDescription(GitDescription.NO_COMMIT, GitDescription.UNTAGGED, 0).asString())
        .isEqualTo("root-0-g0000000");
  }

  @Test
  void asStringWithEmptyCommit() {
    assertThat(new GitDescription("", "1.0.0", 2).asString()).isEqualTo("1.0.0-2-g");
  }

  @Test
  void toStringEqualsAsString() {
    GitDescription description = new GitDescription(COMMIT, "1.0.0-rc.1", 12);
    assertThat(description.toString())
        .isEqualTo(description.asString())
        .isEqualTo("1.0.0-rc.1-12-g0123456");
  }
}
