package lol.wud.gitver.maven;

import lol.wud.gitver.git.GitSituation;

public final class Constants {

  public static final String GITVER_POM_XML_PATH = GitSituation.GITVER_POM_XML_PATH;
  public static final String POM_XML = "pom.xml";
  public static final String REVISION = "revision";
  public static final String REVISION_EXPRESSION = "${" + REVISION + "}";
  public static final String ENFORCER_KEY = "org.apache.maven.plugins:maven-enforcer-plugin";

  private Constants() {}
}
