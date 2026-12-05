package lol.wud.gitver.git;

record GitDescription(String commit, String tag, int distance) implements SimpleDescription {

  public static final String NO_COMMIT = "0".repeat(40);

  public static final String UNTAGGED = "root";

  @Override
  public boolean untagged() {
    return UNTAGGED.equals(tag);
  }

  @Override
  public String shortCommit() {
    return commit.substring(0, Math.min(7, commit.length()));
  }

  public String asString() {
    return tag + "-" + distance + "-g" + shortCommit();
  }

  @Override
  public String toString() {
    return asString();
  }
}
