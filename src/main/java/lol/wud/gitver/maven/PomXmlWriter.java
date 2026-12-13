package lol.wud.gitver.maven;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Optional.ofNullable;
import static lol.wud.gitver.maven.Constants.GITVER_POM_XML_PATH;
import static lol.wud.gitver.maven.Constants.REVISION;
import static lol.wud.gitver.maven.Constants.REVISION_EXPRESSION;

import de.pdark.decentxml.Document;
import de.pdark.decentxml.Element;
import de.pdark.decentxml.Node;
import de.pdark.decentxml.NodeWithChildren;
import de.pdark.decentxml.Text;
import de.pdark.decentxml.XMLParser;
import de.pdark.decentxml.XMLStringSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import lol.wud.gitver.util.GitverException;
import org.apache.maven.model.Model;

/**
 * Serializes a Maven {@link Model} to a pom file by patching the values of the original pom's XML.
 */
class PomXmlWriter {

  private PomXmlWriter() {}

  static Path write(String version, Path locatedPom) {
    Path versionedPomFile =
        Optional.ofNullable(locatedPom.getParent())
            .map(p -> p.resolve(GITVER_POM_XML_PATH))
            .orElseThrow();

    Document versionedPomDoc = readXml(locatedPom);
    Element projectEl = versionedPomDoc.getChild("project");
    try {
      updatePropertyValues(projectEl);
      replaceRevision(projectEl, version);
    } catch (IllegalStateException e) {
      throw new GitverException(
          "Failed to version %s: %s".formatted(locatedPom, e.getMessage()), e);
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
      Files.createDirectories(file.getParent());
      String content = doc.toXML();
      if (!Files.isRegularFile(file) || !content.equals(Files.readString(file, UTF_8))) {
        Files.writeString(file, content, UTF_8);
      }
    } catch (IOException e) {
      throw new GitverException("Failed to write " + file, e);
    }
  }

  private static void replaceRevision(NodeWithChildren parent, String version) {
    for (Node node : parent.getNodes()) {
      if (node instanceof Text text) {
        String value = text.getText();
        if (value.contains(REVISION_EXPRESSION)) {
          text.setText(value.replace(REVISION_EXPRESSION, version));
        }
      } else if (node instanceof NodeWithChildren child) {
        replaceRevision(child, version);
      }
    }
  }

  private static void updatePropertyValues(Element element) {
    Element propertiesEl = element.getChild("properties");
    if (propertiesEl == null) {
      return;
    }

    ofNullable(propertiesEl.getChild(REVISION))
        .ifPresent(
            revisionEl -> {
              int index = propertiesEl.nodeIndexOf(revisionEl);
              propertiesEl.removeNode(index);
              if (index > 0
                  && propertiesEl.getNode(index - 1) instanceof Text text
                  && text.isWhitespace()) {
                propertiesEl.removeNode(index - 1);
              }
            });
  }
}
