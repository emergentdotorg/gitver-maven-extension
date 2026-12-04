package lol.wud.gitver.maven;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import lol.wud.gitver.util.GitverException;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Model;
import org.apache.maven.model.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PomXmlWriterTest {

    private static final String POM = """
        <project>
          <modelVersion>4.0.0</modelVersion>
          <groupId>test.group</groupId>
          <artifactId>project</artifactId>
          <!-- the version -->
          <version>${revision}</version>
          <properties>
            <revision>1.0.0</revision>
            <other>value</other>
          </properties>
          <build>
            <pluginManagement>
              <plugins>
                <plugin>
                  <groupId>test.group</groupId>
                  <artifactId>managed-plugin</artifactId>
                  <version>1.0.0</version>
                  <dependencies>
                    <dependency>
                      <groupId>test.group</groupId>
                      <artifactId>managed-dependency</artifactId>
                      <version>1.0.0</version>
                    </dependency>
                  </dependencies>
                </plugin>
              </plugins>
            </pluginManagement>
          </build>
        </project>
        """;

    @TempDir
    Path tempDir;

    @Test
    void writesUpdatedVersionsPreservingFormatting() throws Exception {
        Path pomFile = tempDir.resolve("pom.xml");
        Files.writeString(pomFile, POM);
        Model model = MavenUtil.readModel(pomFile);
        model.setVersion("2.0.0");
        model.addProperty("other", "changed");
        Plugin managedPlugin =
                model.getBuild().getPluginManagement().getPlugins().get(0);
        managedPlugin.setVersion("2.0.0");
        managedPlugin.getDependencies().get(0).setVersion("2.0.0");

        Path written = PomXmlWriter.write(model, pomFile);

        assertThat(written).hasFileName(Constants.GITVER_POM_XML);
        String xml = Files.readString(written);
        assertThat(xml)
                .contains("<!-- the version -->")
                .contains("<version>2.0.0</version>")
                .contains("<other>changed</other>")
                .doesNotContain("<revision>")
                .doesNotContain("1.0.0");
    }

    @Test
    void writesProfileWithoutId() throws Exception {
        Path pomFile = tempDir.resolve("pom.xml");
        Files.writeString(pomFile, """
            <project>
              <modelVersion>4.0.0</modelVersion>
              <groupId>test.group</groupId>
              <artifactId>project</artifactId>
              <version>${revision}</version>
              <profiles>
                <profile>
                  <properties>
                    <profile.version>${revision}</profile.version>
                  </properties>
                </profile>
              </profiles>
            </project>
            """);
        Model model = MavenUtil.readModel(pomFile);
        model.getProfiles().get(0).addProperty("profile.version", "2.0.0");

        Path written = PomXmlWriter.write(model, pomFile);

        assertThat(Files.readString(written)).contains("<profile.version>2.0.0</profile.version>");
    }

    @Test
    void reportsMismatchOfXmlAndModelAsGitverException() throws Exception {
        Path pomFile = tempDir.resolve("pom.xml");
        Files.writeString(pomFile, POM);
        Model model = MavenUtil.readModel(pomFile);
        Plugin managedPlugin =
                model.getBuild().getPluginManagement().getPlugins().get(0);
        managedPlugin.addDependency(new Dependency());

        assertThatThrownBy(() -> PomXmlWriter.write(model, pomFile))
                .isInstanceOf(GitverException.class)
                .hasMessageContaining(pomFile.toString());
    }

    @Test
    void doesNotRewriteUnchangedFile() throws Exception {
        Path pomFile = tempDir.resolve("pom.xml");
        Files.writeString(pomFile, POM.replace("<other>value</other>", "\n\n<other>value</other>"));
        Model model = MavenUtil.readModel(pomFile);
        Path written = PomXmlWriter.write(model, pomFile);
        FileTime past = FileTime.fromMillis(0);
        Files.setLastModifiedTime(written, past);

        PomXmlWriter.write(model, pomFile);

        assertThat(Files.getLastModifiedTime(written)).isEqualTo(past);
    }
}
