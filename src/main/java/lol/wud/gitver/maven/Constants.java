package lol.wud.gitver.maven;

public final class Constants {

    public static final String GITVER_POM_XML = ".gitver-pom.xml";
    public static final String POM_XML = "pom.xml";
    public static final String REVISION = "revision";
    public static final String REVISION_PLACEHOLDER = "${" + REVISION + "}";
    static final String ENFORCER_KEY = "org.apache.maven.plugins:maven-enforcer-plugin";

    private Constants() {}
}
