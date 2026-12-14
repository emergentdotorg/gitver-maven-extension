# Gitver Maven Extension

A Maven core extension that derives project versions from git: the most recent version tag and the distance to it.

The extension sets the `revision` user property from git. In the `initialize` phase of each project whose version or
parent version is `${revision}`, it writes a copy of the `pom.xml` with `${revision}` replaced by the version to
`target/.gitver-pom.xml`, and uses that copy as the project's POM, so it is the one installed and deployed. The
`.gitver-pom.xml` files are never counted as uncommitted changes.

## Requirements

- Java 21 or later to build, Java 17 or later to use
- Maven 3.9.9 or later
- `git` on the `PATH`; the extension runs it to read the repository

## Setup

Register the extension in `.mvn/extensions.xml`:

```xml
<extensions>
  <extension>
    <groupId>lol.wud.gitver</groupId>
    <artifactId>gitver-maven-extension</artifactId>
    <version>0.0.8</version>
  </extension>
</extensions>
```

Use `${revision}` as the version of each project, or as its parent version:

```xml
<project>
  <groupId>com.example</groupId>
  <artifactId>parent</artifactId>
  <version>${revision}</version>
  <packaging>pom</packaging>
</project>
```

```xml
<project>
  <parent>
    <groupId>com.example</groupId>
    <artifactId>parent</artifactId>
    <version>${revision}</version>
  </parent>
  <artifactId>module</artifactId>
</project>
```

A project that uses `${revision}` for neither its own nor its parent version is left unchanged. Every project of a build
gets the version of the git repository that contains the build's `.mvn` directory.

## Version

The version is calculated from the most recent version tag reachable from `HEAD` by following first parents only (`git
describe --tags --first-parent`). A version tag is a [semantic version](https://semver.org), optionally prefixed with
`v` (`v1.2.3` or `1.2.3`, also `v1.2.3-rc.1` or `1.2.3+build.5`). The minor and patch numbers may be left out (`v1.2`,
`v2`). Other tags, such as `1.2.3.4` or `deploy-prod`, are ignored.

|              Git state               |                                       Version                                        |
|--------------------------------------|--------------------------------------------------------------------------------------|
| on the tag, no uncommitted changes   | the tag without its `v`, e.g. `1.2.3` or `1.2.3-rc.1`                                |
| past the tag, no uncommitted changes | `major.minor.patch` with `patch` incremented plus `-SNAPSHOT`, e.g. `1.2.4-SNAPSHOT` |
| uncommitted changes                  | the same as past the tag, e.g. `1.2.4-SNAPSHOT`                                      |
| no version tag found                 | `0.0.1-SNAPSHOT`                                                                     |

After a pre-release tag the `patch` is not incremented, because the release it leads up to is still unreleased:
`v1.2.3-rc.1` is followed by `1.2.3-SNAPSHOT`. After a tag without a patch number the `minor` is incremented instead,
and after a tag without a `minor` the `major` is: `v1.2` is followed by `1.3-SNAPSHOT`, and `v1` by `2-SNAPSHOT`.

Untracked files count as uncommitted changes. Changes to `.gitver-pom.xml` files are never counted.

A `revision` user or system property (`-Drevision=1.2.3`) takes precedence over the version from git.

## Environment variables

|     Variable     |                                       Description                                       |
|------------------|-----------------------------------------------------------------------------------------|
| `GIT_TAG`        | Use this version tag instead of the repository's, e.g. in CI builds of a detached head. |
| `GITVER_DISABLE` | Set to `true` to ignore git; the version is then `0.0.1-SNAPSHOT`.                      |

## When versioning is skipped

The version falls back to `0.0.1-SNAPSHOT`, with a log message, when the build's `.mvn` directory is not inside a git
work tree or `GITVER_DISABLE=true`. A project is left unchanged when neither its own nor its parent version is
`${revision}`, and its POM is not replaced when `-Dgitver.skipUpdatePom=true`. The extension fails the build when `git`
can't be run, doesn't finish within 30 seconds, or refuses to read the repository (for example, "dubious ownership"
errors that need `git config --global --add safe.directory <path>`).

## Building

```
./mvnw verify              # unit tests
./mvnw verify -Prun-its    # plus the integration tests in src/it
./mvnw spotless:apply      # format poms, Groovy, Java, YAML and Markdown
```

### Logging

|                  Property                   |               Description                |
|---------------------------------------------|------------------------------------------|
| `-Dorg.slf4j.simpleLogger.showLogName=true` | Show slf4j logger names in the maven log |

