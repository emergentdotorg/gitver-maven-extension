package lol.wud.gitver.util;

import java.math.BigInteger;
import java.util.Optional;
import lol.wud.gitver.git.GitSituation;

public class VersionFormatter {

  private final GitSituation situation;

  public VersionFormatter(GitSituation situation) {
    this.situation = situation;
  }

  public Optional<String> formatVersion() {
    if (situation.untagged()) {
      return Optional.empty();
    }

    VersionTag tag =
        VersionTag.parse(situation.tag())
            .orElseThrow(() -> GitverException.of("Not a version tag: {}", situation.tag()));

    boolean dirty = !situation.clean();
    if (!dirty && situation.distance() == 0) {
      return Optional.of(tag.version());
    }

    // A pre-release precedes its release, so snapshots after it still lead up to that release.
    BigInteger patch = tag.isPrerelease() ? tag.patch() : tag.patch().add(BigInteger.ONE);
    StringBuilder sb = new StringBuilder();
    sb.append(tag.major()).append('.').append(tag.minor()).append('.').append(patch);
    if (dirty) {
      sb.append(".dirty");
    }
    return Optional.of(sb.append("-SNAPSHOT").toString());
  }
}
