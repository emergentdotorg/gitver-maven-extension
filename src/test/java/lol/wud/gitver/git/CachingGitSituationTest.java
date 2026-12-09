package lol.wud.gitver.git;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import lol.wud.gitver.TestGit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CachingGitSituationTest {

  private static final String COMMIT = "0123456789abcdef0123456789abcdef01234567";

  @TempDir Path tempDir;

  @Test
  void root_delegatesOnce() {
    CountingGitSituation delegate = new CountingGitSituation(Path.of("/repo"), true, "v1.0.0", 0);
    GitSituation cached = new CachingGitSituation(delegate);

    assertThat(cached.root()).isEqualTo(Path.of("/repo"));
    assertThat(cached.root()).isEqualTo(Path.of("/repo"));
    assertThat(delegate.rootCalls).isOne();
  }

  @Test
  void clean_delegatesOnce() {
    CountingGitSituation delegate = new CountingGitSituation(Path.of("/repo"), false, "v1.0.0", 0);
    GitSituation cached = new CachingGitSituation(delegate);

    assertThat(cached.clean()).isFalse();
    assertThat(cached.clean()).isFalse();
    assertThat(delegate.cleanCalls).isOne();
  }

  @Test
  void gitDescription_delegatesOnce() {
    CountingGitSituation delegate = new CountingGitSituation(Path.of("/repo"), true, "v1.0.0", 3);
    GitSituation cached = new CachingGitSituation(delegate);

    GitDescription first = cached.gitDescription();
    assertThat(cached.gitDescription()).isSameAs(first);
    cached.tag();
    cached.distance();
    cached.commit();
    cached.shortCommit();
    cached.untagged();
    cached.description();
    cached.revision();
    assertThat(delegate.gitDescriptionCalls).isOne();
  }

  @Test
  void derivedValues_onTagClean() {
    GitSituation cached =
        new CachingGitSituation(new CountingGitSituation(Path.of("/repo"), true, "v1.2.3", 0));

    assertThat(cached.tag()).isEqualTo("v1.2.3");
    assertThat(cached.distance()).isZero();
    assertThat(cached.commit()).isEqualTo(COMMIT);
    assertThat(cached.shortCommit()).isEqualTo("0123456");
    assertThat(cached.untagged()).isFalse();
    assertThat(cached.description()).isEqualTo("v1.2.3-0-g0123456");
    assertThat(cached.revision()).contains("1.2.3");
  }

  @Test
  void derivedValues_pastTagDirty() {
    CountingGitSituation delegate = new CountingGitSituation(Path.of("/repo"), false, "1.2.3", 4);
    GitSituation cached = new CachingGitSituation(delegate);

    assertThat(cached.tag()).isEqualTo("1.2.3");
    assertThat(cached.distance()).isEqualTo(4);
    assertThat(cached.description()).isEqualTo("1.2.3-4-g0123456");
    assertThat(cached.revision()).contains("1.2.4.dirty-SNAPSHOT");
    assertThat(cached.revision()).contains("1.2.4.dirty-SNAPSHOT");
    assertThat(delegate.cleanCalls).isOne();
    assertThat(delegate.gitDescriptionCalls).isOne();
  }

  @Test
  void derivedValues_untagged() {
    GitSituation cached =
        new CachingGitSituation(
            new CountingGitSituation(Path.of("/repo"), true, GitDescription.UNTAGGED, 2));

    assertThat(cached.untagged()).isTrue();
    assertThat(cached.revision()).isEmpty();
    assertThat(cached.description()).isEqualTo("root-2-g0123456");
  }

  @Test
  void cached_returnsSameInstance() {
    CountingGitSituation delegate = new CountingGitSituation(Path.of("/repo"), true, "v1.0.0", 0);
    GitSituation cached = new CachingGitSituation(delegate);

    assertThat(cached.cached()).isSameAs(cached);
    assertThat(cached.cached().cached()).isSameAs(cached);
  }

  @Test
  void defaultGitSituation_cachedMatchesUncached() throws Exception {
    TestGit git = TestGit.init(tempDir).commit("init");
    git.tag("v2.0.0");
    git.commit("two");

    GitSituation created = GitSituation.create(tempDir).orElseThrow();
    assertThat(created).isInstanceOf(CachingGitSituation.class);

    GitSituation uncached = DefaultGitSituation.builder().root(created.root()).build();
    GitSituation cached = uncached.cached();
    assertThat(cached).isInstanceOf(CachingGitSituation.class).isNotSameAs(uncached);

    for (GitSituation situation : new GitSituation[] {cached, created}) {
      assertThat(situation.root()).isEqualTo(uncached.root());
      assertThat(situation.clean()).isEqualTo(uncached.clean()).isTrue();
      assertThat(situation.tag()).isEqualTo(uncached.tag()).isEqualTo("v2.0.0");
      assertThat(situation.distance()).isEqualTo(uncached.distance()).isEqualTo(1);
      assertThat(situation.commit()).isEqualTo(uncached.commit());
      assertThat(situation.description()).isEqualTo(uncached.description());
      assertThat(situation.revision()).isEqualTo(uncached.revision()).contains("2.0.1-SNAPSHOT");
    }
  }

  private static final class CountingGitSituation extends GitSituation {

    private final Path root;
    private final boolean clean;
    private final String tag;
    private final int distance;

    int rootCalls;
    int cleanCalls;
    int gitDescriptionCalls;

    CountingGitSituation(Path root, boolean clean, String tag, int distance) {
      this.root = root;
      this.clean = clean;
      this.tag = tag;
      this.distance = distance;
    }

    @Override
    public Path root() {
      rootCalls++;
      return root;
    }

    @Override
    public boolean clean() {
      cleanCalls++;
      return clean;
    }

    @Override
    public GitSituation cached() {
      return new CachingGitSituation(this);
    }

    @Override
    GitDescription gitDescription() {
      gitDescriptionCalls++;
      return new GitDescription(COMMIT, tag, distance);
    }
  }
}
