package lol.wud.gitver.maven;

import static lol.wud.gitver.maven.Constants.REVISION;
import static lol.wud.gitver.maven.Constants.REVISION_PLACEHOLDER;
import static lol.wud.gitver.maven.MavenUtil.getBuild;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.apache.maven.model.BuildBase;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Model;
import org.apache.maven.model.ModelBase;
import org.apache.maven.model.Parent;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginContainer;
import org.apache.maven.model.ReportPlugin;
import org.apache.maven.model.Reporting;
import org.jspecify.annotations.Nullable;

@Slf4j
final class ModelUpdater {

  private final GitverSession session;

  ModelUpdater(GitverSession session) {
    this.session = session;
  }

  static boolean usesRevision(Model projectModel) {
    Optional<String> parentVersion =
        Optional.ofNullable(projectModel.getParent()).map(Parent::getVersion);
    return REVISION_PLACEHOLDER.equals(projectModel.getVersion())
        || parentVersion.filter(REVISION_PLACEHOLDER::equals).isPresent();
  }

  void update(Model projectModel) {
    if (!usesRevision(projectModel)) {
      return;
    }

    String resolvedRevision = session.resolveRevision(projectModel).orElseThrow();
    logUpdate(projectModel, resolvedRevision);
    session.setDefaultRevision(resolvedRevision);
    new Impl(resolvedRevision).update(projectModel);
  }

  private static void logUpdate(Model projectModel, String revision) {
    log.info("Updating version {} -> {}", Coords.of(projectModel).sansVersion(), revision);
  }

  private record Impl(String resolvedRevision) {

    public void update(Model model) {
      Optional.ofNullable(model.getParent()).ifPresent(p -> setVal(p.getVersion(), p::setVersion));
      Optional.ofNullable(model.getVersion()).ifPresent(v -> setVal(v, model::setVersion));
      Properties properties = model.getProperties();
      properties.remove(REVISION);
      updateProperties(properties);
      updateDependencies(model);
      updatePlugins(model);
      updateProfiles(model);
    }

    private void updateProperties(Properties properties) {
      properties.replaceAll((key, val) -> (val instanceof String s) ? resolve(s) : val);
    }

    private void updateProfiles(Model projectModel) {
      projectModel
          .getProfiles()
          .forEach(profile -> {
            updateProperties(profile.getProperties());
            updateDependencies(profile);
            updatePlugins(profile);
          });
    }

    private void updatePlugins(ModelBase model) {
      Optional<BuildBase> build = Optional.ofNullable(getBuild(model));
      build.map(BuildBase::getPlugins).ifPresent(this::updatePlugins);
      build
          .map(BuildBase::getPluginManagement)
          .map(PluginContainer::getPlugins)
          .ifPresent(this::updatePlugins);
      Optional.ofNullable(model.getReporting())
          .map(Reporting::getPlugins)
          .ifPresent(plugins -> update(plugins, Coords::of, ReportPlugin::setVersion));
    }

    private void updatePlugins(List<Plugin> plugins) {
      update(plugins, Coords::of, Plugin::setVersion);
      updateDependencies(
          plugins.stream().flatMap(plugin -> plugin.getDependencies().stream()).toList());
    }

    private void updateDependencies(ModelBase model) {
      updateDependencies(model.getDependencies());
      Optional.ofNullable(model.getDependencyManagement())
          .ifPresent(dm -> updateDependencies(dm.getDependencies()));
    }

    private void updateDependencies(List<Dependency> dependencies) {
      update(dependencies, Coords::of, Dependency::setVersion);
    }

    private <T> void update(
        List<T> elements, Function<T, Coords> coordsOf, BiConsumer<T, String> setter) {
      elements.forEach(el -> setVal(coordsOf.apply(el).version(), v -> setter.accept(el, v)));
    }

    private void setVal(@Nullable String value, Consumer<String> setter) {
      String resolved = resolve(value);
      if (!Objects.equals(value, resolved)) {
        setter.accept(resolved);
      }
    }

    private @Nullable String resolve(@Nullable String value) {
      return value == null ? null : value.replace(REVISION_PLACEHOLDER, resolvedRevision);
    }
  }
}
