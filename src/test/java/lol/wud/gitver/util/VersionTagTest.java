package lol.wud.gitver.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class VersionTagTest {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "0.0.0",
        "1",
        "1.2",
        "v1.2",
        "1.2.3",
        "v1.2.3",
        "v10.20.30",
        "1.2.3-rc1",
        "1.2.3-rc.1",
        "1.2.3-0.alpha-1",
        "1.2.3+build.5",
        "v1.2.3-beta.2+exp.sha.5114f85",
      })
  void acceptsSemanticVersions(String tag) {
    assertThat(VersionTag.isVersionTag(tag)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "v",
        "1.2.3.4",
        "01.2.3",
        "1.2.03",
        "V1.2.3",
        "vv1.2.3",
        "release-1.2.3",
        "1.2.3-",
        "1.2.3-rc.01",
        "1.2.3+",
        "1.2.3-rc_1",
        "deploy-prod",
      })
  void rejectsOtherTags(String tag) {
    assertThat(VersionTag.isVersionTag(tag)).isFalse();
  }

  @Test
  void parse_splitsParts() {
    VersionTag tag = VersionTag.parse("v1.22.333-rc.1+build.7").orElseThrow();

    assertThat(tag.version()).isEqualTo("1.22.333-rc.1+build.7");
    assertThat(tag.major()).isEqualTo(BigInteger.valueOf(1));
    assertThat(tag.minor()).isEqualTo(BigInteger.valueOf(22));
    assertThat(tag.patch()).isEqualTo(BigInteger.valueOf(333));
    assertThat(tag.prerelease()).isEqualTo("rc.1");
    assertThat(tag.build()).isEqualTo("build.7");
    assertThat(tag.isPrerelease()).isTrue();
  }

  @Test
  void parse_release() {
    VersionTag tag = VersionTag.parse("1.2.3").orElseThrow();

    assertThat(tag.version()).isEqualTo("1.2.3");
    assertThat(tag.prerelease()).isNull();
    assertThat(tag.build()).isNull();
    assertThat(tag.isPrerelease()).isFalse();
  }

  @Test
  void parse_rejectsNonVersion() {
    assertThat(VersionTag.parse("v1.02")).isEmpty();
  }
}
