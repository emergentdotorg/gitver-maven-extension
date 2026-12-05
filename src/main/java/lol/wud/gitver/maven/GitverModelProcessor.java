package lol.wud.gitver.maven;

import static lol.wud.gitver.util.IOUtil.canonicalPath;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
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
import org.codehaus.plexus.util.xml.Xpp3Dom;

@Slf4j
@Singleton
@Named("core-default")
public class GitverModelProcessor implements ModelProcessor {

  private final GitverSessionHolder sessionHolder;
  private final Supplier<ModelProcessor> delegate;

  @Inject
  public GitverModelProcessor(GitverSessionHolder sessionHolder, List<ModelProcessor> processors) {
    this.sessionHolder = sessionHolder;
    this.delegate =
        Memoized.by(() -> {
          return processors.stream()
              .filter(processor -> processor != this)
              .findFirst()
              .orElseThrow(
                  () -> new NoSuchElementException("Unable to find default ModelProcessor"));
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
      return model.clone();
    } catch (GitverException e) {
      throw new IOException(e.getMessage(), e);
    }
  }

  @SuppressWarnings("deprecation")
  private Model processModelImpl(Model projectModel, Map<String, ?> options) {
    Source pomSource = (Source) options.get(ModelProcessor.SOURCE);
    if (pomSource == null) {
      return skip(projectModel, "missing pom file");
    }
    projectModel.setPomFile(new File(pomSource.getLocation()));

    File pomFile = projectModel.getPomFile();
    if (!pomFile.getName().endsWith(".xml")) {
      return projectModel;
    }

    Coords projectCoords = Coords.of(projectModel);
    if (StringUtil.isBlank(projectCoords.version())) {
      return skip(projectModel, "indeterminate version");
    }

    SessionState state = sessionHolder.current().orElse(null);
    if (state == null) {
      return skip(projectModel, "missing session");
    }

    GitverContext context = state.context(projectModel).orElse(null);
    if (context == null) {
      return skip(projectModel, "no context");
    }

    if (!context.relatedProjects().contains(projectCoords)) {
      return skip(projectModel, "unrelated project");
    }

    if (!ModelUpdater.usesRevision(projectModel)) {
      warnNotUsingRevision(pomFile);
      return projectModel;
    }

    Model versionedModel =
        state.versionedModels().putIfAbsent(canonicalPath(pomFile), projectModel);
    if (versionedModel != null) {
      return versionedModel;
    }

    context.modelUpdater().update(projectModel);
    PomXmlWriter.write(projectModel, getLocatedPom(projectModel).toPath());
    addUpdatePomMojo(projectModel);
    return projectModel;
  }

  private static Model skip(Model projectModel, String reason) {
    log.debug("skipping model - {} - {}", reason, projectModel.getPomFile());
    return projectModel;
  }

  private static void warnNotUsingRevision(File pomFile) {
    log.warn(
        "skipping model - neither the project nor its parent version is {} - {}",
        Constants.REVISION_PLACEHOLDER,
        pomFile);
  }

  private File getLocatedPom(Model projectModel) {
    // Another ModelProcessor (e.g. polyglot) may have read the model, but we patch the pom XML.
    return locatePom(projectModel.getProjectDirectory());
  }

  // Setting the versioned pom as the model pom right away breaks plugins that update the original
  // pom (e.g. versions-maven-plugin:set), so a build plugin swaps it in at execution instead.
  private static void addUpdatePomMojo(Model projectModel) {
    addToBuild(projectModel, UpdatePomMojo.asPluginWithExecution());
  }

  private static void addToBuild(Model projectModel, Plugin plugin) {
    Build build = getBuild(projectModel);
    build.getPlugins().add(0, plugin);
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
        .flatMap(plugin ->
            Stream.concat(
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
          String updatedUncheckedValue =
              Stream.concat(Stream.of(uncheckedNode.getValue()), Arrays.stream(pluginKeys))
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
