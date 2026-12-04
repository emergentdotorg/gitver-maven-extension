package lol.wud.gitver.maven;

import java.io.File;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.apache.maven.model.Build;
import org.apache.maven.model.Model;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.project.MavenProject;

@Mojo(name = UpdatePomMojo.GOAL, defaultPhase = LifecyclePhase.INITIALIZE, threadSafe = true)
public class UpdatePomMojo extends AbstractMojo {

    static final String GOAL = "update-pom";

    @Parameter(defaultValue = "${project}", readonly = true, required = true)
    private MavenProject project;

    @Override
    public synchronized void execute() {
        getLog().debug("updating pom");
        File versionedPomFile = new File(project.getBasedir(), Constants.GITVER_POM_XML);
        if (versionedPomFile.isFile()) {
            project.setPomFile(versionedPomFile);
            String pluginKey = MavenUtil.gitverCoords().getProjectId();
            Stream.of(project.getModel(), project.getOriginalModel())
                    .map(Model::getBuild)
                    .filter(Objects::nonNull)
                    .map(Build::getPluginsAsMap)
                    .forEach(pluginMap -> pluginMap.remove(pluginKey));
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
