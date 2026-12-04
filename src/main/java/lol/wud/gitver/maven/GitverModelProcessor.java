package lol.wud.gitver.maven;

import static lol.wud.gitver.util.IOUtil.canonicalPath;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;
import lol.wud.gitver.util.GitverException;
import lol.wud.gitver.util.Memoized;
import lol.wud.gitver.util.StringUtil;
import lol.wud.gitver.util.Throwing;
import lombok.extern.slf4j.Slf4j;
import org.apache.maven.building.Source;
import org.apache.maven.model.Build;
import org.apache.maven.model.Model;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.model.building.ModelProcessor;
import org.apache.maven.shared.utils.logging.MessageUtils;
import org.codehaus.plexus.util.xml.Xpp3Dom;

/**
 * Decides which models to version and orchestrates the three steps:
 *
 * <ol>
 *   <li>gather git information
 *   <li>calculate the version
 *   <li>update the maven model
 * </ol>
 */
@Slf4j
@Singleton
@Named("core-default")
public class GitverModelProcessor implements ModelProcessor {

    private final GitverSessionHolder sessionHolder;
    private final Supplier<ModelProcessor> delegate;

    @Inject
    public GitverModelProcessor(GitverSessionHolder sessionHolder, List<ModelProcessor> processors) {
        this.sessionHolder = sessionHolder;
        this.delegate = Memoized.by(() -> {
            ModelProcessor foundDelegate = processors.stream()
                    .filter(processor -> processor != this)
                    .findFirst()
                    .orElseThrow(() -> new NoSuchElementException("Unable to find default ModelProcessor"));
            log.debug("Delegated ModelProcessor : {}", foundDelegate);
            return foundDelegate;
        });
    }

    @Override
    public File locatePom(File projectDirectory) {
        return delegate.get().locatePom(projectDirectory);
    }

    @Override
    public Model read(File input, Map<String, ?> options) throws IOException {
        return processModel(delegate.get().read(input, options), options);
    }

    @Override
    public Model read(Reader input, Map<String, ?> options) throws IOException {
        return processModel(delegate.get().read(input, options), options);
    }

    @Override
    public Model read(InputStream input, Map<String, ?> options) throws IOException {
        return processModel(delegate.get().read(input, options), options);
    }

    public Model processModel(Model projectModel, Map<String, ?> options) throws IOException {
        try {
            Model model = Throwing.uncheck(() -> processModelImpl(projectModel, options));
            // clone to prevent concurrency issues
            return model.clone();
        } catch (GitverException e) {
            // An IOException is attributed as a problem reading this pom.
            throw new IOException(e.getMessage(), e);
        }
    }

    @SuppressWarnings("deprecation")
    private Model processModelImpl(Model projectModel, Map<String, ?> options) {
        // set model pom file
        Source pomSource = (Source) options.get(ModelProcessor.SOURCE);
        if (pomSource != null) {
            projectModel.setPomFile(new File(pomSource.getLocation()));
        } else {
            log.debug("skipping model - missing pom file: {}", Coords.of(projectModel));
            return projectModel;
        }

        File pomFile = projectModel.getPomFile();
        if (!pomFile.getName().endsWith(".xml")) {
            return projectModel;
        }

        Coords projectCoords = Coords.of(projectModel);
        if (StringUtil.isBlank(projectCoords.version())) {
            log.debug("skipping model - indeterminate version - {}", pomFile);
            return projectModel;
        }

        SessionState state = sessionHolder.current().orElse(null);
        if (state == null) {
            log.debug("skipping model - missing session - {}", pomFile);
            return projectModel;
        }

        GitverContext context = state.context(projectModel).orElse(null);
        if (context == null) {
            if (log.isDebugEnabled()) {
                log.debug("skipping model - no context - {}", pomFile);
            }
            return projectModel;
        }

        if (!context.relatedProjects().contains(projectCoords)) {
            if (log.isDebugEnabled()) {
                log.debug("skipping model - unrelated project - {}", pomFile);
            }
            return projectModel;
        }

        if (!ModelUpdater.usesRevision(projectModel)) {
            log.warn(
                    "skipping model - neither the project nor its parent version is {} - {}",
                    Constants.REVISION_PLACEHOLDER,
                    pomFile);
            return projectModel;
        }

        Path path = canonicalPath(pomFile);
        Model versionedModel = state.versionedModels().putIfAbsent(path, projectModel);
        if (versionedModel != null) {
            // already versioned
            return versionedModel;
        }

        if (log.isInfoEnabled()) {
            log.info(MessageUtils.buffer().project(projectCoords.getProjectId()).build());
        }

        context.modelUpdater().update(projectModel);
        PomXmlWriter.write(projectModel, getLocatedPom(projectModel).toPath());
        addUpdatePomMojo(projectModel);

        log.info("");
        return projectModel;
    }

    private File getLocatedPom(Model projectModel) {
        // In case another ModelProcessor is used (e.g. polyglot), we work directly on the pom XML.
        return locatePom(projectModel.getProjectDirectory());
    }

    private static void addUpdatePomMojo(Model projectModel) {
        // The versioned pom can't be set as the model pom immediately because it breaks plugins that
        // also update original pom file (e.g. versions-maven-plugin:set).  Instead, we add a build
        // plugin that sets the project pom to the versioned pom file at execution.
        Plugin plugin = UpdatePomMojo.asPluginWithExecution();
        Set<String> goals = plugin.getExecutions().stream()
                .flatMap(pe -> pe.getGoals().stream())
                .collect(Collectors.toCollection(TreeSet::new));
        log.debug("adding {} goal(s) to the build", goals);
        addToBuild(projectModel, plugin);
    }

    private static void addToBuild(Model projectModel, Plugin plugin) {
        Build build = getBuild(projectModel);
        // Add at index 0 to be executed before any other project plugin, to prevent malfunctions with other plugins
        build.getPlugins().add(0, plugin);
        // Exclude this plugin from maven enforce plugin
        configureEnforcerPlugin(projectModel, plugin.getKey());
    }

    private static Build getBuild(Model projectModel) {
        Build build = projectModel.getBuild();
        if (build == null) {
            build = new Build();
            projectModel.setBuild(build);
        }
        return build;
    }

    private static void configureEnforcerPlugin(Model projectModel, String... pluginKeys) {
        Build build = getBuild(projectModel);
        Stream.of(build, build.getPluginManagement())
                .filter(Objects::nonNull)
                .flatMap(pluginContainer -> pluginContainer.getPlugins().stream())
                .filter(plugin -> Constants.ENFORCER_KEY.equals(plugin.getKey()))
                .flatMap(plugin -> Stream.concat(
                        Stream.of(plugin.getConfiguration()),
                        plugin.getExecutions().stream().map(PluginExecution::getConfiguration)))
                .filter(Xpp3Dom.class::isInstance)
                .map(Xpp3Dom.class::cast)
                .map(configuration -> configuration.getChild("rules"))
                .filter(Objects::nonNull)
                .map(rules -> rules.getChild("requirePluginVersions"))
                .filter(Objects::nonNull)
                .forEach(requirePluginVersionsNode -> {
                    Xpp3Dom uncheckedNode = getOrCreateNode(requirePluginVersionsNode, "unCheckedPluginList");
                    String updatedUncheckedValue = Stream.concat(
                                    Stream.of(uncheckedNode.getValue()), Arrays.stream(pluginKeys))
                            .filter(StringUtil::isNotBlank)
                            .collect(Collectors.joining(","));
                    uncheckedNode.setValue(updatedUncheckedValue);
                });
    }

    private static Xpp3Dom getOrCreateNode(Xpp3Dom parent, String childName) {
        Xpp3Dom child = parent.getChild(childName);
        if (child == null) {
            child = new Xpp3Dom(childName);
            parent.addChild(child);
        }
        return child;
    }
}
