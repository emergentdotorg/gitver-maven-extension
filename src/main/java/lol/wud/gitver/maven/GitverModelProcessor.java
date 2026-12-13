package lol.wud.gitver.maven;

import static lol.wud.gitver.maven.Constants.REVISION_EXPRESSION;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;
import lol.wud.gitver.util.GitverException;
import lol.wud.gitver.util.Memoized;
import lol.wud.gitver.util.StringUtil;
import lombok.extern.slf4j.Slf4j;
import org.apache.maven.building.Source;
import org.apache.maven.model.Build;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.model.building.ModelProcessor;
import org.codehaus.plexus.util.xml.Xpp3Dom;

@Slf4j
@Singleton
@Named("core-default")
public class GitverModelProcessor implements ModelProcessor {

  private final Supplier<ModelProcessor> delegate;

  @Inject
  public GitverModelProcessor(List<ModelProcessor> processors) {
    this.delegate =
        Memoized.by(
            () ->
                processors.stream()
                    .filter(processor -> processor != this)
                    .findFirst()
                    .orElseThrow(
                        () -> new NoSuchElementException("Missing default ModelProcessor")));
  }

  @Override
  public File locatePom(File projectDirectory) {
    return getDelegate().locatePom(projectDirectory);
  }

  @Override
  public Model read(File input, Map<String, ?> options) throws IOException {
    return processModel(getDelegate().read(input, options), options);
  }

  @Override
  public Model read(Reader input, Map<String, ?> options) throws IOException {
    return processModel(getDelegate().read(input, options), options);
  }

  @Override
  public Model read(InputStream input, Map<String, ?> options) throws IOException {
    return processModel(getDelegate().read(input, options), options);
  }

  private ModelProcessor getDelegate() {
    return delegate.get();
  }

  private Model processModel(Model projectModel, Map<String, ?> options) throws IOException {
    try {
      initPomFile(projectModel, options);
      if (usesRevision(projectModel)) {
        addUpdatePomMojo(projectModel);
      }
      return projectModel.clone();
    } catch (GitverException e) {
      throw new IOException(e.getMessage(), e);
    }
  }

  private static void initPomFile(Model projectModel, Map<String, ?> options) {
    Optional.ofNullable(options.get(ModelProcessor.SOURCE))
        .filter(Source.class::isInstance)
        .map(Source.class::cast)
        .map(Source::getLocation)
        .map(File::new)
        .ifPresent(projectModel::setPomFile);
  }

  private static boolean usesRevision(Model projectModel) {
    if (Optional.ofNullable(projectModel.getPomFile())
        .filter(f -> f.getName().endsWith(".xml"))
        .isEmpty()) {
      return false;
    }

    return Stream.of(
            Optional.ofNullable(projectModel.getVersion()),
            Optional.ofNullable(projectModel.getParent()).map(Parent::getVersion))
        .filter(Optional::isPresent)
        .map(Optional::get)
        .anyMatch(REVISION_EXPRESSION::equals);
  }

  /**
   * Setting the versioned pom as the model pom right away breaks plugins that update the original
   * pom (e.g. versions-maven-plugin:set), so a build plugin swaps it in at execution instead.
   */
  private static void addUpdatePomMojo(Model projectModel) {
    Plugin plugin = UpdatePomMojo.asPluginWithExecution();
    String pluginKey = plugin.getKey();
    Build build = getBuild(projectModel);
    if (!build.getPluginsAsMap().containsKey(pluginKey)) {
      build.getPlugins().add(0, plugin);
    }
    configureEnforcerPlugin(projectModel, pluginKey);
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
        .flatMap(
            plugin ->
                Stream.concat(
                    Stream.of(plugin.getConfiguration()),
                    plugin.getExecutions().stream().map(PluginExecution::getConfiguration)))
        .filter(Xpp3Dom.class::isInstance)
        .map(Xpp3Dom.class::cast)
        .map(configuration -> configuration.getChild("rules"))
        .filter(Objects::nonNull)
        .map(rules -> rules.getChild("requirePluginVersions"))
        .filter(Objects::nonNull)
        .forEach(
            requirePluginVersionsNode -> {
              Xpp3Dom uncheckedNode =
                  getOrCreateNode(requirePluginVersionsNode, "unCheckedPluginList");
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
