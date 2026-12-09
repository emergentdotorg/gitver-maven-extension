package lol.wud.gitver.maven;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import lol.wud.gitver.util.GitverException;
import org.apache.maven.model.Model;
import org.apache.maven.model.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PomXmlWriterTest {

  private static final String POM =
      """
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
                <version>${project.version}</version>
                <dependencies>
                  <dependency>
                    <groupId>test.group</groupId>
                    <artifactId>managed-dependency</artifactId>
                    <version>${project.version}</version>
                  </dependency>
                </dependencies>
              </plugin>
            </plugins>
          </pluginManagement>
        </build>
      </project>
      """;

  @TempDir Path tempDir;

  @Test
  void writesUpdatedVersionsPreservingFormatting() throws Exception {
    Path pomFile = tempDir.resolve("pom.xml");
    Files.writeString(pomFile, POM);
    Model model = MavenUtil.readModel(pomFile);
    String version = "2.0.0";
    model.setVersion(version);
    model.addProperty("other", "changed");
    Plugin managedPlugin = model.getBuild().getPluginManagement().getPlugins().get(0);
    managedPlugin.setVersion(version);
    managedPlugin.getDependencies().get(0).setVersion(version);

    Path written = PomXmlWriter.write(version, pomFile);

    assertThat(written.toString()).endsWith(Constants.GITVER_POM_XML_PATH);
    String xml = Files.readString(written);
    assertThat(xml)
        .contains("<!-- the version -->")
        .contains("<version>2.0.0</version>")
        .doesNotContain("<revision>")
        .doesNotContain("1.0.0");
  }

  @Test
  void preservesBlankLinesAndRemovesRevisionPropertyCleanly() throws Exception {
    Path pomFile =
        writePom(
            """
            <project>
              <artifactId>project</artifactId>
              <version>${revision}</version>

              <properties>
                <revision>1.0.0</revision>
                <other>value</other>
              </properties>

              <description>
                first

                second
              </description>
            </project>
            """);

    String xml = Files.readString(PomXmlWriter.write("2.0.0", pomFile));

    assertThat(xml)
        .isEqualTo(
            """
            <project>
              <artifactId>project</artifactId>
              <version>2.0.0</version>

              <properties>
                <other>value</other>
              </properties>

              <description>
                first

                second
              </description>
            </project>
            """);
  }

  @Test
  void doesNotRewriteUnchangedFile() throws Exception {
    String version = "2.0.0";
    Path pomFile = tempDir.resolve("pom.xml");
    Files.writeString(pomFile, POM.replace("<other>value</other>", "\n\n<other>value</other>"));
    Path written = PomXmlWriter.write(version, pomFile);
    FileTime past = FileTime.fromMillis(0);
    Files.setLastModifiedTime(written, past);

    PomXmlWriter.write(version, pomFile);

    assertThat(Files.getLastModifiedTime(written)).isEqualTo(past);
  }

  @Test
  void writesToGitverPomPathRelativeToPomDirectory() throws Exception {
    Path pomFile = tempDir.resolve("pom.xml");
    Files.writeString(pomFile, POM);

    Path written = PomXmlWriter.write("2.0.0", pomFile);

    assertThat(written).isEqualTo(tempDir.resolve(Constants.GITVER_POM_XML_PATH)).isRegularFile();
  }

  @Test
  void replacesRevisionInParentPluginConfigurationAndScm() throws Exception {
    Path pomFile =
        writePom(
            """
            <project>
              <parent>
                <groupId>test.group</groupId>
                <artifactId>parent</artifactId>
                <version>${revision}</version>
              </parent>
              <artifactId>child</artifactId>
              <scm>
                <url>https://example.com/tree/${revision}</url>
                <tag>v${revision}</tag>
              </scm>
              <build>
                <plugins>
                  <plugin>
                    <artifactId>some-plugin</artifactId>
                    <configuration>
                      <nested>
                        <deep>${revision}</deep>
                      </nested>
                    </configuration>
                  </plugin>
                </plugins>
              </build>
            </project>
            """);

    String xml = Files.readString(PomXmlWriter.write("3.1.4", pomFile));

    assertThat(xml)
        .contains("<version>3.1.4</version>")
        .contains("<url>https://example.com/tree/3.1.4</url>")
        .contains("<tag>v3.1.4</tag>")
        .contains("<deep>3.1.4</deep>")
        .doesNotContain("${revision}");
  }

  @Test
  void replacesMultipleAndEmbeddedOccurrencesInOneTextNode() throws Exception {
    Path pomFile =
        writePom(
            """
            <project>
              <version>${revision}</version>
              <description>prefix-${revision}-suffix and ${revision}${revision}</description>
            </project>
            """);

    String xml = Files.readString(PomXmlWriter.write("1.2.3", pomFile));

    assertThat(xml).contains("<description>prefix-1.2.3-suffix and 1.2.31.2.3</description>");
  }

  @Test
  void leavesOtherExpressionsUntouched() throws Exception {
    Path pomFile =
        writePom(
            """
            <project>
              <version>${revision}</version>
              <name>${project.artifactId} ${revisionX} ${ revision } $revision</name>
            </project>
            """);

    String xml = Files.readString(PomXmlWriter.write("1.2.3", pomFile));

    assertThat(xml)
        .contains("<version>1.2.3</version>")
        .contains("<name>${project.artifactId} ${revisionX} ${ revision } $revision</name>");
  }

  @Test
  void removesOnlyRevisionFromProjectProperties() throws Exception {
    Path pomFile =
        writePom(
            """
            <project>
              <version>${revision}</version>
              <properties>
                <before>a</before>
                <revision>1.0.0</revision>
                <after>${revision}</after>
              </properties>
            </project>
            """);

    String xml = Files.readString(PomXmlWriter.write("2.0.0", pomFile));

    assertThat(xml)
        .doesNotContain("<revision>")
        .contains("<before>a</before>")
        .contains("<after>2.0.0</after>");
  }

  @Test
  void keepsRevisionPropertyInsideProfiles() throws Exception {
    Path pomFile =
        writePom(
            """
            <project>
              <version>${revision}</version>
              <properties>
                <revision>1.0.0</revision>
              </properties>
              <profiles>
                <profile>
                  <id>p</id>
                  <properties>
                    <revision>9.9.9</revision>
                  </properties>
                </profile>
              </profiles>
            </project>
            """);

    String xml = Files.readString(PomXmlWriter.write("2.0.0", pomFile));

    assertThat(xml)
        .doesNotContain("<revision>1.0.0</revision>")
        .contains("<revision>9.9.9</revision>")
        .contains("<version>2.0.0</version>");
  }

  @Test
  void preservesCommentsAndFormatting() throws Exception {
    String pom =
        """
        <?xml version="1.0" encoding="UTF-8"?>
        <!-- header comment -->
        <project   xmlns="http://maven.apache.org/POM/4.0.0">
            <artifactId>a</artifactId>  <!-- trailing -->

            <version
              >${revision}</version>
          <description><![CDATA[keep ${revision} <raw>]]></description>
        </project>
        """;
    Path pomFile = writePom(pom);

    String xml = Files.readString(PomXmlWriter.write("2.0.0", pomFile));

    assertThat(xml)
        .isEqualTo(
            """
            <?xml version="1.0" encoding="UTF-8"?>
            <!-- header comment -->
            <project   xmlns="http://maven.apache.org/POM/4.0.0">
                <artifactId>a</artifactId>  <!-- trailing -->

                <version
                  >2.0.0</version>
              <description><![CDATA[keep 2.0.0 <raw>]]></description>
            </project>
            """);
  }

  @Test
  void handlesPomWithoutProperties() throws Exception {
    Path pomFile =
        writePom(
            """
            <project>
              <artifactId>a</artifactId>
              <version>${revision}</version>
            </project>
            """);

    String xml = Files.readString(PomXmlWriter.write("2.0.0", pomFile));

    assertThat(xml)
        .isEqualTo(
            """
            <project>
              <artifactId>a</artifactId>
              <version>2.0.0</version>
            </project>
            """);
  }

  @Test
  void missingPomThrowsGitverException() {
    Path pomFile = tempDir.resolve("missing/pom.xml");

    assertThatThrownBy(() -> PomXmlWriter.write("2.0.0", pomFile))
        .isInstanceOf(GitverException.class)
        .hasMessageContaining(pomFile.toString());
  }

  @Test
  void overwritesStaleGitverPom() throws Exception {
    Path pomFile = writePom(POM);
    Path stale = tempDir.resolve(Constants.GITVER_POM_XML_PATH);
    Files.createDirectories(stale.getParent());
    Files.writeString(stale, "<project>stale</project>");

    Path written = PomXmlWriter.write("2.0.0", pomFile);

    assertThat(written).isEqualTo(stale);
    assertThat(Files.readString(written))
        .doesNotContain("stale")
        .contains("<version>2.0.0</version>");
  }

  @Test
  void rewritesWhenVersionChanges() throws Exception {
    Path pomFile = writePom(POM);
    PomXmlWriter.write("2.0.0", pomFile);

    Path written = PomXmlWriter.write("2.0.1", pomFile);

    assertThat(Files.readString(written))
        .contains("<version>2.0.1</version>")
        .doesNotContain("2.0.0");
  }

  private Path writePom(String content) throws Exception {
    Path pomFile = tempDir.resolve("pom.xml");
    Files.writeString(pomFile, content);
    return pomFile;
  }
}
