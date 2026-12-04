package lol.wud.gitver.maven;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.file.Path;
import org.apache.maven.execution.DefaultMavenExecutionRequest;
import org.apache.maven.model.Build;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginManagement;
import org.apache.maven.model.Profile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModelUpdaterTest {

    private static final String GROUP = "test.group";
    private static final String REVISION = "${revision}";
    private static final String RESOLVED = "2.0.0";

    @TempDir
    Path tempDir;

    @Test
    void updatesProjectVersionAndRevisionReferences() {
        Model model = model(REVISION);
        model.addDependency(dependency("related", REVISION));
        model.addDependency(dependency("pinned", "1.0"));
        model.addProperty("other.version", REVISION + "-extra");

        updater().update(model);

        assertThat(model.getVersion()).isEqualTo(RESOLVED);
        assertThat(model.getDependencies()).extracting(Dependency::getVersion).containsExactly(RESOLVED, "1.0");
        assertThat(model.getProperties()).containsEntry("other.version", RESOLVED + "-extra");
        assertThat(model.getProperties()).doesNotContainKey("revision");
    }

    @Test
    void updatesParentVersionWhenOnlyParentUsesRevision() {
        Model model = model("4.5.6");
        model.setParent(parent(REVISION));

        assertThat(ModelUpdater.usesRevision(model)).isTrue();
        updater().update(model);

        assertThat(model.getParent().getVersion()).isEqualTo(RESOLVED);
        assertThat(model.getVersion()).isEqualTo("4.5.6");
    }

    @Test
    void leavesModelWithoutRevisionUnchanged() {
        Model model = model("4.5.6");
        model.setParent(parent("1.0"));
        model.addDependency(dependency("related", REVISION));

        assertThat(ModelUpdater.usesRevision(model)).isFalse();
        updater().update(model);

        assertThat(model.getParent().getVersion()).isEqualTo("1.0");
        assertThat(model.getDependencies().get(0).getVersion()).isEqualTo(REVISION);
    }

    @Test
    void updatesEachPluginDependencyOnce() {
        Plugin plugin = plugin(dependency("related", REVISION));
        Plugin managedPlugin = plugin(dependency("related", REVISION));
        PluginManagement pluginManagement = new PluginManagement();
        pluginManagement.addPlugin(managedPlugin);
        Build build = new Build();
        build.addPlugin(plugin);
        build.setPluginManagement(pluginManagement);
        Model model = model(REVISION);
        model.setBuild(build);

        updater().update(model);

        assertThat(plugin.getDependencies().get(0).getVersion()).isEqualTo(RESOLVED);
        assertThat(managedPlugin.getDependencies().get(0).getVersion()).isEqualTo(RESOLVED);
    }

    @Test
    void updatesProfiles() {
        Profile profile = new Profile();
        profile.addProperty("profile.version", REVISION);
        profile.addDependency(dependency("related", REVISION));
        Model model = model(REVISION);
        model.addProfile(profile);

        updater().update(model);

        assertThat(profile.getProperties()).containsEntry("profile.version", RESOLVED);
        assertThat(profile.getDependencies().get(0).getVersion()).isEqualTo(RESOLVED);
    }

    private static ModelUpdater updater() {
        GitverSession session = GitverSession.from(new DefaultMavenExecutionRequest());
        session.getUserProperties().setProperty(Constants.REVISION, RESOLVED);
        return new ModelUpdater(session);
    }

    private Model model(String version) {
        Model model = new Model();
        model.setGroupId(GROUP);
        model.setArtifactId("project");
        model.setVersion(version);
        model.addProperty(Constants.REVISION, "0.0.1-SNAPSHOT");
        model.setPomFile(new File(tempDir.toFile(), Constants.POM_XML));
        return model;
    }

    private static Parent parent(String version) {
        Parent parent = new Parent();
        parent.setGroupId(GROUP);
        parent.setArtifactId("parent");
        parent.setVersion(version);
        return parent;
    }

    private static Dependency dependency(String artifactId, String version) {
        Dependency dependency = new Dependency();
        dependency.setGroupId(GROUP);
        dependency.setArtifactId(artifactId);
        dependency.setVersion(version);
        return dependency;
    }

    private static Plugin plugin(Dependency dependency) {
        Plugin plugin = new Plugin();
        plugin.setGroupId("org.example");
        plugin.setArtifactId("some-plugin");
        plugin.setVersion("3.0");
        plugin.addDependency(dependency);
        return plugin;
    }
}
