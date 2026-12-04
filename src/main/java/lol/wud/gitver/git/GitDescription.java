package lol.wud.gitver.git;

/**
 * A commit, the most recent tag reachable from that commit, and the number of first-parent commits since the tag.
 */
record GitDescription(String commit, String tag, int distance) implements SimpleDescription {

    /** The commit representing a repository with no commits at all. */
    public static final String NO_COMMIT = "0".repeat(40);

    /** The tag for a commit that no real tag is reachable from. */
    public static final String UNTAGGED = "root";

    @Override
    public boolean untagged() {
        return UNTAGGED.equals(tag);
    }

    @Override
    public String shortCommit() {
        return commit.substring(0, Math.min(7, commit.length()));
    }

    /** Mimics the `git describe` command output. */
    public String asString() {
        return tag + "-" + distance + "-g" + shortCommit();
    }

    @Override
    public String toString() {
        return asString();
    }
}
