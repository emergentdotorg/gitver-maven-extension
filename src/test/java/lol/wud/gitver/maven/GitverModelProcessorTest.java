package lol.wud.gitver.maven;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import org.apache.maven.building.FileSource;
import org.apache.maven.model.Build;
import org.apache.maven.model.Model;
import org.apache.maven.model.Parent;
import org.apache.maven.model.Plugin;
import org.apache.maven.model.PluginExecution;
import org.apache.maven.model.PluginManagement;
import org.apache.maven.model.building.ModelProcessor;
import org.codehaus.plexus.util.xml.Xpp3Dom;
import org.codehaus.plexus.util.xml.Xpp3DomBuilder;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GitverModelProcessorTest {

  private static final String GITVER_KEY =
      MavenUtil.gitverCoords().groupId() + ":" + MavenUtil.gitverCoords().artifactId();
  private static final String OTHER_KEY = "org.example:other-plugin";

  @TempDir File tempDir;

  @Test
  void addsPluginForOwnRevisionVersion() throws Exception {
    Model result = process(model("${revision}", null), pomXml());

    assertThat(pluginKeys(result)).containsExactly(GITVER_KEY);
    Plugin plugin = result.getBuild().getPlugins().get(0);
    assertThat(plugin.getVersion()).isEqualTo(MavenUtil.gitverCoords().version());
    assertThat(plugin.getExecutions())
        .singleElement()
        .satisfies(e -> assertThat(e.getGoals()).containsExactly(UpdatePomMojo.GOAL));
  }

  @Test
  void addsPluginForParentRevisionVersion() throws Exception {
    Model result = process(model(null, "${revision}"), pomXml());

    assertThat(pluginKeys(result)).containsExactly(GITVER_KEY);
  }

  @Test
  void skipsWhenRevisionNotUsed() throws Exception {
    Model result = process(model("1.0.0", "2.0.0"), pomXml());

    assertThat(result.getBuild()).isNull();
  }

  @Test
  void skipsWhenVersionOnlyContainsRevision() throws Exception {
    Model result = process(model("${revision}-SNAPSHOT", "1-${revision}"), pomXml());

    assertThat(result.getBuild()).isNull();
  }

  @Test
  void skipsNonXmlPom() throws Exception {
    Model result = process(model("${revision}", null), new File(tempDir, "foo-1.0.pom"));

    assertThat(result.getBuild()).isNull();
    assertThat(result.getPomFile()).isEqualTo(new File(tempDir, "foo-1.0.pom"));
  }

  @Test
  void skipsWhenSourceMissing() throws Exception {
    StubProcessor stub = new StubProcessor(model("${revision}", null));

    Model result = new GitverModelProcessor(List.of(stub)).read(new File("pom.xml"), Map.of());

    assertThat(result.getPomFile()).isNull();
    assertThat(result.getBuild()).isNull();
  }

  @Test
  void setsPomFileFromSource() throws Exception {
    File pom = pomXml();

    Model result = process(model("1.0.0", null), pom);

    assertThat(result.getPomFile()).isEqualTo(pom.getAbsoluteFile());
  }

  @Test
  void doesNotAddPluginTwice() throws Exception {
    Model model = model("${revision}", null);
    Plugin existing = plugin(GITVER_KEY);
    existing.setVersion("0.0.1");
    build(model).addPlugin(existing);

    Model result = process(model, pomXml());

    assertThat(pluginKeys(result)).containsExactly(GITVER_KEY);
    assertThat(result.getBuild().getPlugins().get(0).getVersion()).isEqualTo("0.0.1");
  }

  @Test
  void keepsExistingPluginsAfterGitverPlugin() throws Exception {
    Model model = model("${revision}", null);
    build(model).addPlugin(plugin(OTHER_KEY));
    build(model).addPlugin(plugin("org.example:third-plugin"));

    Model result = process(model, pomXml());

    assertThat(pluginKeys(result))
        .containsExactly(GITVER_KEY, OTHER_KEY, "org.example:third-plugin");
  }

  @Test
  void createsUncheckedPluginListInEnforcerConfiguration() throws Exception {
    Model model = model("${revision}", null);
    Plugin enforcer = plugin(Constants.ENFORCER_KEY);
    enforcer.setConfiguration(
        dom("<configuration><rules><requirePluginVersions/></rules>" + "</configuration>"));
    build(model).addPlugin(enforcer);

    Model result = process(model, pomXml());

    assertThat(uncheckedList(enforcer(result).getConfiguration())).isEqualTo(GITVER_KEY);
  }

  @Test
  void appendsToUncheckedPluginListInEnforcerConfiguration() throws Exception {
    Model model = model("${revision}", null);
    Plugin enforcer = plugin(Constants.ENFORCER_KEY);
    enforcer.setConfiguration(enforcerConfig("a:b,c:d"));
    build(model).addPlugin(enforcer);

    Model result = process(model, pomXml());

    assertThat(uncheckedList(enforcer(result).getConfiguration()))
        .isEqualTo("a:b,c:d," + GITVER_KEY);
  }

  @Test
  void treatsBlankUncheckedPluginListAsEmpty() throws Exception {
    Model model = model("${revision}", null);
    Plugin enforcer = plugin(Constants.ENFORCER_KEY);
    enforcer.setConfiguration(enforcerConfig("  "));
    build(model).addPlugin(enforcer);

    Model result = process(model, pomXml());

    assertThat(uncheckedList(enforcer(result).getConfiguration())).isEqualTo(GITVER_KEY);
  }

  @Test
  void updatesEnforcerExecutionConfiguration() throws Exception {
    Model model = model("${revision}", null);
    Plugin enforcer = plugin(Constants.ENFORCER_KEY);
    PluginExecution withList = new PluginExecution();
    withList.setId("with-list");
    withList.setConfiguration(enforcerConfig("a:b"));
    PluginExecution withoutList = new PluginExecution();
    withoutList.setId("without-list");
    withoutList.setConfiguration(
        dom("<configuration><rules><requirePluginVersions/></rules>" + "</configuration>"));
    PluginExecution unrelated = new PluginExecution();
    unrelated.setId("unrelated");
    unrelated.setConfiguration(
        dom(
            "<configuration><rules><banDuplicatePomDependencyVersions/>"
                + "</rules></configuration>"));
    enforcer.addExecution(withList);
    enforcer.addExecution(withoutList);
    enforcer.addExecution(unrelated);
    build(model).addPlugin(enforcer);

    Model result = process(model, pomXml());

    Map<String, PluginExecution> executions = enforcer(result).getExecutionsAsMap();
    assertThat(
            uncheckedList(Objects.requireNonNull(executions.get("with-list")).getConfiguration()))
        .isEqualTo("a:b," + GITVER_KEY);
    assertThat(
            uncheckedList(
                Objects.requireNonNull(executions.get("without-list")).getConfiguration()))
        .isEqualTo(GITVER_KEY);
    assertThat(Objects.requireNonNull(executions.get("unrelated")).getConfiguration())
        .isEqualTo(
            dom(
                "<configuration><rules><banDuplicatePomDependencyVersions/>"
                    + "</rules></configuration>"));
  }

  @Test
  void updatesEnforcerInPluginManagement() throws Exception {
    Model model = model("${revision}", null);
    Plugin enforcer = plugin(Constants.ENFORCER_KEY);
    enforcer.setConfiguration(enforcerConfig("a:b"));
    PluginManagement pluginManagement = new PluginManagement();
    pluginManagement.addPlugin(enforcer);
    build(model).setPluginManagement(pluginManagement);

    Model result = process(model, pomXml());

    assertThat(
            uncheckedList(
                Objects.requireNonNull(
                        result
                            .getBuild()
                            .getPluginManagement()
                            .getPluginsAsMap()
                            .get(Constants.ENFORCER_KEY))
                    .getConfiguration()))
        .isEqualTo("a:b," + GITVER_KEY);
  }

  @Test
  void leavesNonEnforcerPluginsUntouched() throws Exception {
    Model model = model("${revision}", null);
    Plugin other = plugin(OTHER_KEY);
    other.setConfiguration(enforcerConfig("a:b"));
    build(model).addPlugin(other);

    Model result = process(model, pomXml());

    assertThat(
            uncheckedList(
                Objects.requireNonNull(result.getBuild().getPluginsAsMap().get(OTHER_KEY))
                    .getConfiguration()))
        .isEqualTo("a:b");
  }

  @Test
  void leavesEnforcerUntouchedWhenRevisionNotUsed() throws Exception {
    Model model = model("1.0.0", null);
    Plugin enforcer = plugin(Constants.ENFORCER_KEY);
    enforcer.setConfiguration(enforcerConfig("a:b"));
    build(model).addPlugin(enforcer);

    Model result = process(model, pomXml());

    assertThat(pluginKeys(result)).containsExactly(Constants.ENFORCER_KEY);
    assertThat(uncheckedList(result.getBuild().getPlugins().get(0).getConfiguration()))
        .isEqualTo("a:b");
  }

  @Test
  void allReadVariantsProcessModel() throws Exception {
    Map<String, ?> options = Map.of(ModelProcessor.SOURCE, new FileSource(pomXml()));
    StubProcessor stub = new StubProcessor(model("${revision}", null));
    GitverModelProcessor processor = new GitverModelProcessor(List.of(stub));

    Model fromFile = processor.read(new File(tempDir, "pom.xml"), options);
    Model fromReader = processor.read(new StringReader(""), options);
    Model fromStream = processor.read(new ByteArrayInputStream(new byte[0]), options);

    assertThat(stub.reads).containsExactly("file", "reader", "stream");
    assertThat(pluginKeys(fromFile)).containsExactly(GITVER_KEY);
    assertThat(pluginKeys(fromReader)).containsExactly(GITVER_KEY);
    assertThat(pluginKeys(fromStream)).containsExactly(GITVER_KEY);
  }

  @Test
  void returnsCloneOfDelegateModel() throws Exception {
    StubProcessor stub = new StubProcessor(model("1.0.0", null));
    Map<String, ?> options = Map.of(ModelProcessor.SOURCE, new FileSource(pomXml()));

    Model result = new GitverModelProcessor(List.of(stub)).read(new StringReader(""), options);

    assertThat(result).isNotSameAs(stub.returned.get(0));
    assertThat(result.getVersion()).isEqualTo("1.0.0");
  }

  @Test
  void locatePomDelegates() {
    StubProcessor stub = new StubProcessor(new Model());

    File located = new GitverModelProcessor(List.of(stub)).locatePom(tempDir);

    assertThat(located).isEqualTo(new File(tempDir, "located.xml"));
  }

  @Test
  void skipsItselfWhenChoosingDelegate() {
    List<ModelProcessor> processors = new ArrayList<>();
    GitverModelProcessor processor = new GitverModelProcessor(processors);
    processors.add(processor);
    processors.add(new StubProcessor(new Model()));

    assertThat(processor.locatePom(tempDir)).isEqualTo(new File(tempDir, "located.xml"));
  }

  @Test
  void missingDelegateThrowsOnUse() {
    GitverModelProcessor processor = new GitverModelProcessor(List.of());

    assertThatThrownBy(() -> processor.locatePom(tempDir))
        .isInstanceOf(NoSuchElementException.class);
    assertThatThrownBy(() -> processor.read(new StringReader(""), Map.of()))
        .isInstanceOf(NoSuchElementException.class);
  }

  private File pomXml() {
    return new File(tempDir, "pom.xml");
  }

  private static Model process(Model model, File pom) throws Exception {
    GitverModelProcessor processor = new GitverModelProcessor(List.of(new StubProcessor(model)));
    return processor.read(pom, Map.of(ModelProcessor.SOURCE, new FileSource(pom)));
  }

  private static Model model(@Nullable String version, @Nullable String parentVersion) {
    Model model = new Model();
    model.setGroupId("org.example");
    model.setArtifactId("demo");
    model.setVersion(version);
    if (parentVersion != null) {
      Parent parent = new Parent();
      parent.setGroupId("org.example");
      parent.setArtifactId("parent");
      parent.setVersion(parentVersion);
      model.setParent(parent);
    }
    return model;
  }

  private static Build build(Model model) {
    if (model.getBuild() == null) {
      model.setBuild(new Build());
    }
    return model.getBuild();
  }

  private static Plugin plugin(String key) {
    int colon = key.indexOf(':');
    Plugin plugin = new Plugin();
    plugin.setGroupId(key.substring(0, colon));
    plugin.setArtifactId(key.substring(colon + 1));
    return plugin;
  }

  private static Plugin enforcer(Model model) {
    return Objects.requireNonNull(model.getBuild().getPluginsAsMap().get(Constants.ENFORCER_KEY));
  }

  private static List<String> pluginKeys(Model model) {
    return model.getBuild().getPlugins().stream().map(Plugin::getKey).toList();
  }

  private static Xpp3Dom enforcerConfig(String unchecked) {
    return dom(
        "<configuration><rules><requirePluginVersions><unCheckedPluginList>"
            + unchecked
            + "</unCheckedPluginList></requirePluginVersions></rules></configuration>");
  }

  private static Xpp3Dom dom(String xml) {
    try {
      return Xpp3DomBuilder.build(new StringReader(xml), false);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private static String uncheckedList(Object configuration) {
    return ((Xpp3Dom) configuration)
        .getChild("rules")
        .getChild("requirePluginVersions")
        .getChild("unCheckedPluginList")
        .getValue();
  }

  private static final class StubProcessor implements ModelProcessor {
    private final Model model;
    private final List<String> reads = new ArrayList<>();
    private final List<Model> returned = new ArrayList<>();

    StubProcessor(Model model) {
      this.model = model;
    }

    private Model next() {
      Model next = model.clone();
      returned.add(next);
      return next;
    }

    @Override
    public File locatePom(File projectDirectory) {
      return new File(projectDirectory, "located.xml");
    }

    @Override
    public Model read(File input, Map<String, ?> options) {
      reads.add("file");
      return next();
    }

    @Override
    public Model read(Reader input, Map<String, ?> options) {
      reads.add("reader");
      return next();
    }

    @Override
    public Model read(InputStream input, Map<String, ?> options) {
      reads.add("stream");
      return next();
    }
  }
}
