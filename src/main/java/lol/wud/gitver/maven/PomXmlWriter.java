package lol.wud.gitver.maven;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.toMap;
import static lol.wud.gitver.maven.Constants.GITVER_POM_XML;
import static lol.wud.gitver.maven.Constants.REVISION;

import de.pdark.decentxml.Document;
import de.pdark.decentxml.Element;
import de.pdark.decentxml.XMLParser;
import de.pdark.decentxml.XMLStringSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import lol.wud.gitver.util.GitverException;
import lombok.extern.slf4j.Slf4j;
import org.apache.maven.model.BuildBase;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Model;
import org.apache.maven.model.ModelBase;
import org.apache.maven.model.Parent;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.Profile;
import org.apache.maven.model.ReportPlugin;
import org.apache.maven.model.Reporting;

/**
 * Serializes a Maven {@link Model} to a pom file by patching the values of the original pom's XML.
 */
@Slf4j
class PomXmlWriter {

    /** The id maven gives a profile that has none. */
    private static final String DEFAULT_PROFILE_ID = "default";

    private PomXmlWriter() {}

    /**
     * Writes the git versioned pom next to the project, derived from the pom at <code>locatedPom
     * </code> and the already updated <code>projectModel</code>.
     *
     * @return the written file
     */
    static Path write(Model projectModel, Path locatedPom) {
        Model model = projectModel.clone();

        Path versionedPomFile = model.getProjectDirectory().toPath().resolve(GITVER_POM_XML);
        log.info("generating {}", versionedPomFile);

        model.getProperties().remove(REVISION);
        model.getProfiles().forEach(profile -> profile.getProperties().remove(REVISION));

        Document versionedPomDoc = readXml(locatedPom);
        Element projectEl = versionedPomDoc.getChild("project");
        try {
            updateParentVersion(projectEl, model.getParent());
            updateVersion(projectEl, model);
            updatePropertyValues(projectEl, model);
            updateDependencyVersion(projectEl, model);
            updatePlugins(projectEl, model.getBuild(), model.getReporting());
            updateProfiles(projectEl, model.getProfiles());
        } catch (IllegalStateException e) {
            throw new GitverException("Failed to version %s: %s".formatted(locatedPom, e.getMessage()), e);
        }
        writeXml(versionedPomFile, versionedPomDoc);
        return versionedPomFile;
    }

    private static Document readXml(Path file) {
        try {
            String xml = Files.readString(file, UTF_8);
            return new XMLParser().parse(new XMLStringSource(xml));
        } catch (IOException e) {
            throw new GitverException("Failed to read " + file, e);
        }
    }

    private static void writeXml(Path file, Document doc) {
        try {
            String content = doc.toXML().replaceAll("\n\\s*\n", "\n");
            if (!Files.isRegularFile(file) || !content.equals(Files.readString(file, UTF_8))) {
                Files.writeString(file, content, UTF_8);
            }
        } catch (IOException e) {
            throw new GitverException("Failed to write " + file, e);
        }
    }

    private static void updatePropertyValues(Element element, ModelBase model) {
        Element propertiesEl = element.getChild("properties");
        if (propertiesEl == null) {
            return;
        }

        ofNullable(propertiesEl.getChild(REVISION)).ifPresent(node -> {
            propertiesEl.removeNode(node);
            log.debug("Removed project revision property");
        });

        // getChildren() returns a copy, so the revision property is removed through its parent
        propertiesEl
                .getChildren()
                .forEach(propertyEl -> ofNullable(model.getProperties().getProperty(propertyEl.getName()))
                        .filter(v -> !v.equals(propertyEl.getText()))
                        .ifPresent(propertyEl::setText));
    }

    private static void updateProfiles(Element projectEl, List<Profile> profiles) {
        Element profilesEl = projectEl.getChild("profiles");
        if (profilesEl == null) {
            return;
        }
        Map<String, Profile> profileMap = profiles.stream().collect(toMap(Profile::getId, it -> it));
        for (Element profileEl : profilesEl.getChildren("profile")) {
            String profileId = ofNullable(profileEl.getChild("id"))
                    .map(el -> el.getText().trim())
                    .orElse(DEFAULT_PROFILE_ID);
            Profile profile = profileMap.get(profileId);
            if (profile == null) {
                throw new IllegalStateException("xml profile without model: " + profileId);
            }
            updatePropertyValues(profileEl, profile);
            updateDependencyVersion(profileEl, profile);
            updatePlugins(profileEl, profile.getBuild(), profile.getReporting());
        }
    }

    private static void updateParentVersion(Element projectEl, Parent parent) {
        ofNullable(projectEl.getChild("parent")).ifPresent(parentEl -> {
            ofNullable(parentEl.getChild("version")).ifPresent(el -> el.setText(parent.getVersion()));
        });
    }

    private static void updateVersion(Element projectEl, Model projectModel) {
        ofNullable(projectEl.getChild("version")).ifPresent(versionEl -> versionEl.setText(projectModel.getVersion()));
    }

    private static void updateDependencyVersion(Element element, ModelBase model) {
        ofNullable(element.getChild("dependencies"))
                .ifPresent(dependenciesEl -> updateDependencyVersion(dependenciesEl, model.getDependencies()));
        ofNullable(element.getChild("dependencyManagement"))
                .map(dmEl -> dmEl.getChild("dependencies"))
                .ifPresent(dependenciesEl -> updateDependencyVersion(
                        dependenciesEl, model.getDependencyManagement().getDependencies()));
    }

    private static void updateDependencyVersion(Element dependenciesEl, List<Dependency> dependencies) {
        forEachPair(dependenciesEl.getChildren(), dependencies, (dependencyEl, dependency) -> {
            if (!Objects.equals(dependency.getManagementKey(), getDependencyManagementKey(dependencyEl))) {
                throw new IllegalStateException("xml and model dependencies differ in order");
            }

            ofNullable(dependencyEl.getChild("version")).ifPresent(dependencyVersionEl -> {
                dependencyVersionEl.setText(dependency.getVersion());
            });
        });
    }

    private static String getDependencyManagementKey(Element element) {
        Element groupId = element.getChild("groupId");
        Element artifactId = element.getChild("artifactId");
        Element type = element.getChild("type");
        Element classifier = element.getChild("classifier");
        return (groupId != null ? groupId.getText().trim() : "")
                + ":"
                + (artifactId != null ? artifactId.getText().trim() : "")
                + ":"
                + (type != null ? type.getText().trim() : "jar")
                + (classifier != null ? ":" + classifier.getText().trim() : "");
    }

    private static void updatePlugins(Element projectEl, BuildBase build, Reporting reporting) {
        ofNullable(projectEl.getChild("build")).ifPresent(buildEl -> {
            ofNullable(buildEl.getChild("plugins"))
                    .ifPresent(pluginsEl -> updatePlugins(pluginsEl, build.getPlugins()));
            ofNullable(buildEl.getChild("pluginManagement"))
                    .map(el -> el.getChild("plugins"))
                    .ifPresent(pluginsEl ->
                            updatePlugins(pluginsEl, build.getPluginManagement().getPlugins()));
        });

        ofNullable(projectEl.getChild("reporting"))
                .map(reportingEl -> reportingEl.getChild("plugins"))
                .ifPresent(pluginsEl -> updateReportPluginVersions(pluginsEl, reporting.getPlugins()));
    }

    private static void updatePlugins(Element pluginsEl, List<Plugin> plugins) {
        forEachPair(pluginsEl.getChildren(), plugins, (pluginEl, plugin) -> {
            if (!Objects.equals(plugin.getKey(), getPluginKey(pluginEl))) {
                throw new IllegalStateException("xml and model plugins differ in order");
            }

            ofNullable(pluginEl.getChild("version"))
                    .ifPresent(pluginVersionEl -> pluginVersionEl.setText(plugin.getVersion()));

            Element dependenciesEl = pluginEl.getChild("dependencies");
            List<Dependency> dependencies = plugin.getDependencies();
            if (!dependencies.isEmpty() && dependenciesEl != null) {
                updateDependencyVersion(dependenciesEl, dependencies);
            }
        });
    }

    private static void updateReportPluginVersions(Element pluginsEl, List<ReportPlugin> plugins) {
        forEachPair(pluginsEl.getChildren(), plugins, (pluginEl, plugin) -> {
            if (!Objects.equals(plugin.getKey(), getPluginKey(pluginEl))) {
                throw new IllegalStateException("xml and model report plugins differ in order");
            }

            ofNullable(pluginEl.getChild("version"))
                    .ifPresent(pluginVersionEl -> pluginVersionEl.setText(plugin.getVersion()));
        });
    }

    private static String getPluginKey(Element element) {
        Element groupId = element.getChild("groupId");
        Element artifactId = element.getChild("artifactId");
        return "%s:%s"
                .formatted(
                        ofNullable(groupId).map(el -> el.getText().trim()).orElse("org.apache.maven.plugins"),
                        ofNullable(artifactId).map(el1 -> el1.getText().trim()).orElse(""));
    }

    private static <T1, T2> void forEachPair(
            Collection<T1> collection1, Collection<T2> collection2, BiConsumer<T1, T2> consumer) {
        if (collection1.size() != collection2.size()) {
            throw new IllegalStateException(
                    "xml has %d elements but the model has %d".formatted(collection1.size(), collection2.size()));
        }

        Iterator<T1> iter1 = collection1.iterator();
        Iterator<T2> iter2 = collection2.iterator();
        while (iter1.hasNext() && iter2.hasNext()) {
            consumer.accept(iter1.next(), iter2.next());
        }
    }
}
