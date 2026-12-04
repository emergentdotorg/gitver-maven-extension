package lol.wud.gitver.maven;

import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lol.wud.gitver.util.StringUtil;
import lombok.With;
import org.apache.maven.artifact.versioning.ComparableVersion;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.ReportPlugin;
import org.apache.maven.project.MavenProject;
import org.jspecify.annotations.Nullable;

record Coords(
        @With String groupId, @With String artifactId, @With String version) implements Comparable<Coords> {

    private static final Comparator<Coords> COMPARATOR = Comparator.comparing(Coords::groupId)
            .thenComparing(Coords::artifactId)
            .thenComparing(coords -> new ComparableVersion(coords.version()));

    Coords(@Nullable String groupId, @Nullable String artifactId, @Nullable String version) {
        this.groupId = Optional.ofNullable(groupId).orElse("");
        this.artifactId = Optional.ofNullable(artifactId).orElse("");
        this.version = Optional.ofNullable(version).orElse("");
    }

    public static Coords of(@Nullable String groupId, @Nullable String artifactId) {
        return of(groupId, artifactId, null);
    }

    public static Coords of(@Nullable String groupId, @Nullable String artifactId, @Nullable String version) {
        return new Coords(groupId, artifactId, version);
    }

    public static Coords of(Model model) {
        String groupId = Optional.ofNullable(model.getGroupId())
                .or(() -> Optional.ofNullable(model.getParent()).map(Parent::getGroupId))
                .orElse(null);
        String version = Optional.ofNullable(model.getVersion())
                .or(() -> Optional.ofNullable(model.getParent()).map(Parent::getVersion))
                .orElse(null);
        return of(groupId, model.getArtifactId(), version);
    }

    public static Coords of(Parent parent) {
        return of(parent.getGroupId(), parent.getArtifactId(), parent.getVersion());
    }

    public static Coords of(Dependency dependency) {
        return of(dependency.getGroupId(), dependency.getArtifactId(), dependency.getVersion());
    }

    public static Coords of(Plugin plugin) {
        return of(plugin.getGroupId(), plugin.getArtifactId(), plugin.getVersion());
    }

    public static Coords of(ReportPlugin plugin) {
        return of(plugin.getGroupId(), plugin.getArtifactId(), plugin.getVersion());
    }

    public static Coords of(MavenProject project) {
        return of(project.getGroupId(), project.getArtifactId(), project.getVersion());
    }

    public String getProjectId() {
        return sansVersion().toString();
    }

    public Coords sansVersion() {
        return StringUtil.isEmpty(version) ? this : withVersion("");
    }

    @Override
    public String toString() {
        return Stream.of(groupId, artifactId, version)
                .filter(StringUtil::isNotEmpty)
                .collect(Collectors.joining(":"));
    }

    @Override
    public int compareTo(Coords o) {
        return COMPARATOR.compare(this, o);
    }
}
