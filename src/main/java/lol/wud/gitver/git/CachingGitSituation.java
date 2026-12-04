package lol.wud.gitver.git;

import java.nio.file.Path;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
@RequiredArgsConstructor(access = AccessLevel.PUBLIC)
class CachingGitSituation extends GitSituation {

    GitSituation delegate;

    @Getter(lazy = true)
    Path root = delegate.root();

    @Getter(lazy = true)
    boolean clean = delegate.clean();

    @Getter(lazy = true, value = AccessLevel.PACKAGE)
    GitDescription gitDescription = delegate.gitDescription();

    @Override
    public GitSituation cached() {
        return this;
    }
}
