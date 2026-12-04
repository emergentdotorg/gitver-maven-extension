package lol.wud.gitver.maven;

import static lol.wud.gitver.util.IOUtil.canonicalPath;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lol.wud.gitver.util.IOUtil;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.jspecify.annotations.Nullable;

record RelatedProjects(Set<Coords> coords) {

    RelatedProjects {
        coords = Collections.unmodifiableSortedSet(new TreeSet<>(coords));
    }

    public static RelatedProjects create(Path mvnRoot, Path gitRoot, Model projectModel) {
        Set<Coords> coords = new HashSet<>();
        collect(coords, canonicalPath(mvnRoot), canonicalPath(gitRoot), projectModel);
        return new RelatedProjects(coords);
    }

    public boolean contains(Coords project) {
        return coords.contains(project.sansVersion());
    }

    private static void collect(Set<Coords> coords, Path mvnRoot, Path gitRoot, Model projectModel) {
        if (!coords.add(Coords.of(projectModel).sansVersion())) {
            return;
        }

        Predicate<Path> isRelated = pom -> isRelated(mvnRoot, gitRoot, pom);

        // check for related parent project within parent directory
        parentPomPath(projectModel)
                .filter(isRelated)
                .map(MavenUtil::readModel)
                .filter(pm -> Coords.of(projectModel.getParent()).equals(Coords.of(pm)))
                .ifPresent(model -> collect(coords, mvnRoot, gitRoot, model));

        // search for parent project by directory hierarchy
        pomPath(projectModel)
                .filter(isRelated)
                .map(MavenUtil::readModel)
                .filter(model -> {
                    // check if parent has module that points to current project directory
                    Path pomPath = canonicalPath(projectModel.getPomFile());
                    return getModules(model).stream().map(IOUtil::canonicalPath).anyMatch(pomPath::equals);
                })
                .ifPresent(model -> collect(coords, mvnRoot, gitRoot, model));

        //  process modules
        getModules(projectModel)
                .forEach(modulePom -> collect(coords, mvnRoot, gitRoot, MavenUtil.readModel(modulePom)));
    }
    private static final Predicate<Path> relevant = path -> Files.isRegularFile(path) && path.toString().endsWith(".xml");

    @SuppressWarnings("unused")
    private static void collectx(Map<Path, Model> modelCache, Path rawPath) {
        Path pomPath = rawPath.toAbsolutePath().normalize();
        if (relevant.negate().or(modelCache::containsKey).test(pomPath)) {
            return;
        }

        Model projectModel = MavenUtil.readModel(pomPath);
        modelCache.put(pomPath, projectModel);

        Optional<String> parentRelativePath = Optional.ofNullable(projectModel.getParent()).map(Parent::getRelativePath);
        List<String> moduleRelativePaths = projectModel.getModules();

        Stream.concat(parentRelativePath.stream(), moduleRelativePaths.stream())
            .map(relPath ->  projectModel.getProjectDirectory().toPath().resolve(relPath))
            .map(resPath -> !Files.isDirectory(resPath) ? resPath : resPath.resolve(Constants.POM_XML))
            .forEach(pomFilePath -> collectx(modelCache, pomFilePath));
    }

    private static boolean isRelated(Path mvnRoot, Path gitRoot, Path pomFile) {
        Path pomPath = canonicalPath(pomFile);
        return Files.isRegularFile(pomPath)
                // only project pom files ends in .xml, dependency poms from repositories ends in .pom
                && pomPath.toString().endsWith(".xml")
                && pomPath.startsWith(mvnRoot)
                // only pom files within git directory are treated as project pom files
                && pomPath.startsWith(gitRoot);
    }

    private static Set<Path> getModules(Model projectModel) {
        Path projectDir = projectModel.getProjectDirectory().toPath();
        return Stream.concat(
                        projectModel.getModules().stream(),
                        projectModel.getProfiles().stream().flatMap(profile -> profile.getModules().stream()))
                .map(module -> pomFile(projectDir, module))
                .filter(Files::isRegularFile)
                .collect(Collectors.toSet());
    }

    private static Optional<Path> pomPath(Model projectModel) {
        return Optional.ofNullable(projectModel.getPomFile())
                .map(file -> file.toPath().toAbsolutePath().normalize());
    }

    private static Optional<Path> parentPomPath(Model projectModel) {
        return Optional.ofNullable(projectModel.getParent())
                .map(Parent::getRelativePath)
                .map(relpath -> pomFile(projectModel, relpath));
    }

    private static @Nullable Path pomFile(Model projectModel, String relativePath) {
        File dir = projectModel.getProjectDirectory();
        return dir == null ? null : pomFile(dir.toPath(), relativePath);
    }

    private static Path pomFile(Path dir, String relativePath) {
        Path modulePomFile = dir.resolve(relativePath);
        if (Files.isDirectory(modulePomFile)) {
            modulePomFile = modulePomFile.resolve(Constants.POM_XML);
        }
        return modulePomFile;
    }
}
