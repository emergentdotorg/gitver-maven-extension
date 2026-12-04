package lol.wud.gitver.maven;

import static lol.wud.gitver.maven.Constants.REVISION;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import lol.wud.gitver.git.GitSituation;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.apache.maven.execution.MavenExecutionRequest;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.jspecify.annotations.Nullable;

@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class GitverSession {

    @Getter
    private final ConcurrentHashMap<Path, GitSituation> situations = new ConcurrentHashMap<>();

    /** Models seen so far by project directory, searched for inherited properties. */
    private final ConcurrentHashMap<Path, Model> models = new ConcurrentHashMap<>();

    @Getter
    private final MavenExecutionRequest request;

    public static GitverSession from(MavenSession session) {
        return from(session.getRequest());
    }

    public static GitverSession from(MavenExecutionRequest request) {
        return new GitverSession(request);
    }

    public void setDefaultRevision(String revision) {
        Properties userProps = getUserProperties();
        if (Stream.of(userProps, getSystemProperties()).noneMatch(p -> p.containsKey(REVISION))) {
            userProps.put(REVISION, revision);
        }
    }

    public Properties getUserProperties() {
        return request.getUserProperties();
    }

    public Properties getSystemProperties() {
        return request.getSystemProperties();
    }

    public Optional<String> resolveRevision(Model projectModel) {
        return Optional.ofNullable(findPropertyValue(REVISION, ancestorProperties(projectModel)));
    }

    private @Nullable String findPropertyValue(String key, @Nullable Properties... properties) {
        Stream<Properties> userAndSys = Stream.of(getUserProperties(), getSystemProperties());
        return Stream.concat(userAndSys, Arrays.stream(properties))
                .filter(Objects::nonNull)
                .map(props -> props.getProperty(key))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private Properties[] ancestorProperties(Model projectModel) {
        File pomFile = projectModel.getPomFile();
        Path directory = pomFile == null
                ? null
                : pomFile.toPath().toAbsolutePath().normalize().getParent();
        if (directory != null) {
            models.put(directory.normalize(), projectModel);
        }
        return ancestorProperties(projectModel, directory);
    }

    private Properties[] ancestorProperties(Model projectModel, @Nullable Path directory) {
        List<Properties> props = new ArrayList<>();
        props.add(projectModel.getProperties());
        Set<Path> visited = new HashSet<>();
        Model current = projectModel;
        Path dir = directory;
        while (dir != null && visited.add(dir)) {
            Parent parent = current.getParent();
            if (parent == null) {
                break;
            }
            String relativePath = parent.getRelativePath();
            if (relativePath != null && relativePath.isEmpty()) {
                break;
            }
            Path target = dir.resolve(relativePath == null ? "../pom.xml" : relativePath)
                    .normalize();
            // relativePath may name a directory instead of the pom file
            Path parentDir = (Files.isDirectory(target) ? target : target.getParent());
            Model ancestor = parentDir == null ? null : models.get(parentDir);
            if (ancestor == null) {
                break;
            }
            props.add(ancestor.getProperties());
            current = ancestor;
            dir = parentDir;
        }
        return props.toArray(new Properties[0]);
    }
}
