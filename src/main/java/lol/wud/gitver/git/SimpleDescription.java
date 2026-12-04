package lol.wud.gitver.git;

interface SimpleDescription {
    String commit();

    String shortCommit();

    String tag();

    int distance();

    boolean untagged();
}
