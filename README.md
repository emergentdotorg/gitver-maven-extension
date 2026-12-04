# Gitver Maven Extension

A Maven core extension that derives project versions from git: the most recent version tag and the distance to it.

The extension sets the `revision` property from git and replaces `${revision}` in the poms of the project and its
related projects (parents and modules in the same git repository). It writes the result to `.gitver-pom.xml` next to
each `pom.xml`, and attaches that file as the installed and deployed POM. Add `.gitver-pom.xml` to your `.gitignore`; it
is never counted as an uncommitted change either way.

## Requirements

- Java 17 or later
- `git` on the `PATH`; the extension runs it to read the repository

## Setup

Register the extension in `.mvn/extensions.xml`:

```xml
<extensions>
  <extension>
    <groupId>lol.wud.gitver</groupId>
    <artifactId>gitver-maven-extension</artifactId>
    <version>0.0.1</version>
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

  <properties>
    <!-- used when the repository has no tag -->
    <revision>0.0.1-SNAPSHOT</revision>
  </properties>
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

A related project that uses `${revision}` for neither its own nor its parent version is left unchanged, with a warning.
All projects of a build must be in a single git repository.

## Version

The version is calculated from the most recent version tag reachable from `HEAD` by following first parents only (`git
describe --tags --first-parent`). A version tag is a [semantic version](https://semver.org), optionally prefixed with
`v` (`v1.2.3` or `1.2.3`, also `v1.2.3-rc.1` or `1.2.3+build.5`). Other tags, such as `v1.2`, `1.2.3.4` or
`deploy-prod`, are ignored.

|              Git state               |                                       Version                                        |
|--------------------------------------|--------------------------------------------------------------------------------------|
| on the tag, no uncommitted changes   | the tag without its `v`, e.g. `1.2.3` or `1.2.3-rc.1`                                |
| past the tag, no uncommitted changes | `major.minor.patch` with `patch` incremented plus `-SNAPSHOT`, e.g. `1.2.4-SNAPSHOT` |
| uncommitted changes                  | as above plus `.dirty`, e.g. `1.2.4.dirty-SNAPSHOT`                                  |
| no version tag found                 | the `revision` property already in the pom                                           |

After a pre-release tag the `patch` is not incremented, because the release it leads up to is still unreleased:
`v1.2.3-rc.1` is followed by `1.2.3-SNAPSHOT`.

Untracked files count as uncommitted changes, except `.gitver-pom.xml` files.

A `revision` given as a user or system property (e.g. `-Drevision=1.2.3`) takes precedence over the version from git.

## Environment variables

|     Variable     |                                       Description                                       |
|------------------|-----------------------------------------------------------------------------------------|
| `GIT_TAG`        | Use this version tag instead of the repository's, e.g. in CI builds of a detached head. |
| `GITVER_DISABLE` | Set to `true` to disable the extension.                                                 |

## When versioning is skipped

The extension leaves a project unchanged, and logs why, when the pom is not inside a git work tree, when
`GITVER_DISABLE=true`, or when neither the project nor its parent version is `${revision}`. It fails the build when
`git` can't be run, doesn't finish within 30 seconds, or refuses to read the repository (for example, "dubious
ownership" errors that need `git config --global --add safe.directory <path>`).

## Logging

|                  Property                   |               Description                |
|---------------------------------------------|------------------------------------------|
| `-Dorg.slf4j.simpleLogger.showLogName=true` | Show slf4j logger names in the maven log |

## Building

```
./mvnw verify              # unit tests
./mvnw verify -Prun-its    # plus the integration tests in src/it
./mvnw spotless:apply      # format poms, Groovy, YAML and Markdown
kempt format               # format Java (google-java-format) and whitespace
```

Java formatting is checked with [kempt](https://github.com/ZacSweers/kempt) (`kempt check`), which CI runs on every pull
request. To format staged files automatically on each commit, install its pre-commit hook once per clone:

```
kempt install-hook
```

