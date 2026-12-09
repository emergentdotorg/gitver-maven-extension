package lol.wud.gitver.maven;

import static lol.wud.gitver.maven.Constants.REVISION_EXPRESSION;

import java.io.File;
import java.util.List;
import java.util.Optional;
import javax.inject.Inject;
import lombok.extern.slf4j.Slf4j;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.model.locator.ModelLocator;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

@Slf4j
@Mojo(name = UpdatePomMojo.GOAL, defaultPhase = LifecyclePhase.INITIALIZE, threadSafe = true)
public class UpdatePomMojo extends AbstractMojo {

  static final String GOAL = "update-pom";
  private static final String REVEXP = REVISION_EXPRESSION;

  @Parameter(property = "gitver.skipUpdatePom", defaultValue = "false")
  private boolean skip;

  @Parameter(defaultValue = "${project}", readonly = true, required = true)
  private MavenProject project;

  @Inject ModelLocator modelLocator;

  @Override
  public void execute() {
    if (skip) {
      return;
    }
    File originalPomFile = modelLocator.locatePom(project.getBasedir());
    Model model = MavenUtil.readModel(originalPomFile);

    String version = null;
    if (REVEXP.equals(Optional.ofNullable(model.getParent()).map(Parent::getVersion).orElse(""))) {
      version = project.getModel().getParent().getVersion();
    } else if (REVEXP.equals(model.getVersion())) {
      version = project.getModel().getVersion();
    }
    if (version == null) {
      return;
    }

    File versionedPomFile = PomXmlWriter.write(version, originalPomFile.toPath()).toFile();
    if (versionedPomFile.isFile()) {
      project.setPomFile(versionedPomFile);
    }
  }

  static Plugin asPluginWithExecution() {
    Coords coords = MavenUtil.gitverCoords();
    Plugin plugin = new Plugin();
    plugin.setGroupId(coords.groupId());
    plugin.setArtifactId(coords.artifactId());
    plugin.setVersion(coords.version());
    PluginExecution execution = new PluginExecution();
    execution.setId(GOAL);
    execution.setGoals(List.of(GOAL));
    plugin.addExecution(execution);
    return plugin;
  }
}
