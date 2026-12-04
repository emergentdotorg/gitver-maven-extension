package lol.wud.gitver.util;

import static lol.wud.gitver.util.StringUtil.nonNullOrElse;

import java.util.Optional;
import java.util.regex.Matcher;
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

        boolean dirty = !situation.clean();
        boolean snapshot = dirty || situation.distance() != 0;

        Matcher tag = VersionUtil.matchVersion(situation.tag());
        String major = nonNullOrElse(tag.group("major"), "0");
        String minor = nonNullOrElse(tag.group("minor"), "0");
        String patch = nonNullOrElse(tag.group("patch"), "0");

        String micro = snapshot ? VersionUtil.inc(patch) : patch;

        StringBuilder sb =
                new StringBuilder(major).append(".").append(minor).append(".").append(micro);
        if (dirty) {
            sb.append(".dirty");
        }
        if (snapshot) {
            sb.append("-SNAPSHOT");
        }
        return Optional.of(VersionUtil.slugify(sb.toString()));
    }
}
