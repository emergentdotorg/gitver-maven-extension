package lol.wud.gitver.util;

import java.math.BigInteger;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * A tag naming a release: a <a href="https://semver.org">semantic version</a>, optionally prefixed
 * with {@code v}. Every such version is also a valid Maven version.
 */
public record VersionTag(
    String version,
    BigInteger major,
    @Nullable BigInteger minor,
    @Nullable BigInteger patch,
    @Nullable String prerelease,
    @Nullable String build) {

  private static final String NUMBER = "0|[1-9]\\d*";
  private static final String PRERELEASE_ID = "0|[1-9]\\d*|\\d*[a-zA-Z-][0-9a-zA-Z-]*";
  private static final String BUILD_ID = "[0-9a-zA-Z-]+";

  static final Pattern PATTERN =
      Pattern.compile(
          "v?(?<version>"
              + "(?<major>%1$s)(?:\\.(?<minor>%1$s))?(?:\\.(?<patch>%1$s))?".formatted(NUMBER)
              + "(?:-(?<prerelease>(?:%1$s)(?:\\.(?:%1$s))*))?".formatted(PRERELEASE_ID)
              + "(?:\\+(?<build>%1$s(?:\\.%1$s)*))?".formatted(BUILD_ID)
              + ")");

  public static boolean isVersionTag(String tag) {
    return PATTERN.matcher(tag).matches();
  }

  public static Optional<VersionTag> parse(String tag) {
    Matcher m = PATTERN.matcher(tag);
    if (!m.matches()) {
      return Optional.empty();
    }
    return Optional.of(
        new VersionTag(
            m.group("version"),
            new BigInteger(m.group("major")),
            Optional.ofNullable(m.group("minor")).map(BigInteger::new).orElse(null),
            Optional.ofNullable(m.group("patch")).map(BigInteger::new).orElse(null),
            m.group("prerelease"),
            m.group("build")));
  }

  public boolean isPrerelease() {
    return prerelease != null;
  }
}
