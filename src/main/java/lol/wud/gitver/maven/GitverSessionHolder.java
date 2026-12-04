package lol.wud.gitver.maven;

import java.util.Optional;
import javax.inject.Named;
import javax.inject.Singleton;
import org.jspecify.annotations.Nullable;

@Singleton
@Named("gitver-session")
public class GitverSessionHolder {

    private volatile @Nullable SessionState state;

    void start(GitverSession session) {
        state = new SessionState(session);
    }

    void end() {
        state = null;
    }

    Optional<SessionState> current() {
        return Optional.ofNullable(state);
    }
}
