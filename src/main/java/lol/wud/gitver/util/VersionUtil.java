package lol.wud.gitver.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class VersionUtil {

    static final Pattern VERSION_PATTERN = Pattern.compile("""
        .*?(?<version>\
        (?<core>(?<major>\\d+)(?:\\.(?<minor>\\d+)(?:\\.(?<patch>\\d+))?)?)\
        (?:\\.(?<build>\\d+))?(?:-(?<label>.*))?\
        )|\
        """);

    private VersionUtil() {}

    public static String slugify(String value) {
        return value.replace("/", "-");
    }

    public static Matcher matchVersion(String input) {
        Matcher matcher = VERSION_PATTERN.matcher(input);
        //noinspection ResultOfMethodCallIgnored
        matcher.find();

        return matcher;
    }

    public static String inc(String number) {
        String sanitized = number.isEmpty() ? "0" : number;
        return String.format("%01d", Long.parseLong(sanitized) + 1);
    }
}
