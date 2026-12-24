# Maven Dependency Analyzer

Compare two Maven dependency trees or trace how a dependency entered a project. The CLI reads JSON exported by the Maven Dependency Plugin and works offline once built.

## Build

Install Git and JDK 21 (for example, Eclipse Temurin). The included wrapper downloads Maven 3.9.11 and build dependencies on first use, so allow network access. In a fresh terminal, run

~~~sh
git clone https://github.com/zidaneb29/maven-dependency-analyzer.git
cd maven-dependency-analyzer
~~~

Choose the build commands for your shell.

**Windows PowerShell**

```powershell
java -version
.\mvnw.cmd -v
.\mvnw.cmd clean verify
```

**Linux**

```sh
sh ./mvnw clean verify
```

Expect `BUILD SUCCESS`. If Maven uses the wrong Java version, set `JAVA_HOME` to your JDK 21 directory and put its `bin` first on `PATH`. Run the samples from the repository root. Each command prints its result and exits.

The executable JAR at `target/analyzer.jar` includes Jackson. In IntelliJ IDEA, open `pom.xml` as a project, select JDK 21 as the project SDK and use the Maven Wrapper for Maven builds.

## Compare two trees

```sh
java -jar target/analyzer.jar compare samples/before.json samples/after.json
```

```text
Unique dependencies: 5 -> 6

Added (2)
  junit:junit:jar 4.13.2 (direct)
  org.hamcrest:hamcrest-core:jar 1.3 (transitive)

Removed (1)
  commons-io:commons-io:jar 2.15.1 (direct)

Version changed (2)
  org.apache.httpcomponents:httpclient:jar 4.5.13 (direct) -> 4.5.14 (direct)
  org.apache.httpcomponents:httpcore:jar 4.4.13 (transitive) -> 4.4.16 (transitive)
```

The first file is the baseline. Counts exclude the root project and count each dependency identity once. Unchanged dependencies contribute to the totals.

## Find a path

```sh
java -jar target/analyzer.jar path samples/after.json org.apache.httpcomponents:httpcore
```

```text
Transitive
com.example:catalog:jar:1.1
  -> org.apache.httpcomponents:httpclient:jar:4.5.14
  -> org.apache.httpcomponents:httpcore:jar:4.4.16
```

Use `groupId:artifactId[:type[:classifier]]`. The short form selects an unclassified JAR. For a classified artifact, supply both type and classifier, for example `com.example:catalog:jar:tests`. The output includes the version as the last field.

| Exit code | Meaning |
| --- | --- |
| 0 | Successful comparison, including differences, or a path was found |
| 1 | Dependency absent from the supplied tree |
| 2 | Invalid command, unreadable file or invalid input |

## Export your own data

Run the following in the Maven module you want to inspect. Use its wrapper or replace `.\mvnw.cmd` with `mvn` if Maven is installed.

```powershell
.\mvnw.cmd org.apache.maven.plugins:maven-dependency-plugin:3.8.1:tree "-DoutputType=json" "-DoutputFile=before.json"
```

Repeat after changing dependencies with `-DoutputFile=after.json`. Keep profiles, scopes and filters consistent. Pass the two file paths to `compare`. Quote paths containing spaces.

## Design and limitations

Each node requires nonblank strings for `groupId`, `artifactId` and `version`. Keep numeric-looking versions quoted. JSON numbers can lose meaningful distinctions such as `1.10` versus `1.1`.

- Jackson maps one resolved module tree per file to recursive Java records. The CLI expects a JSON object. It cannot combine reactor modules or recover paths Maven omitted from the export.
- The Maven dependency key consists of group ID, artifact ID, type and classifier. Missing type defaults to `jar`. Missing and empty classifiers are equivalent. A type or classifier change creates a removal and an addition.
- Version strings are compared exactly. Scope, optional status and changes in directness alone do not trigger a report entry. The analyzer does not resolve conflicts or rank versions.
- A breadth-first traversal indexes nodes in a `LinkedHashMap` for fast lookup and stable reporting. Root children are direct. Deeper dependencies are transitive. The first occurrence wins, including when conflicting versions appear in verbose input. Prefer standard resolved exports.
- Path lookup uses a FIFO queue and parent links to reconstruct one shortest route. JSON order breaks ties. Both traversals visit repeated subtrees because each occurrence can have different children.

## Complexity

Let n and m count node occurrences in the two trees. For path lookup, V counts node occurrences and E counts parent-child links. The bounds assume bounded coordinate lengths and include the parsed trees in memory.

| Operation | Time | Space |
| --- | --- | --- |
| Compare | O(n + m) expected | O(n + m) |
| Find a path | O(V + E) worst case | O(V) |

Comparison builds two indexes and scans each once with expected constant-time hash lookups. Indexes and report entries use space proportional to the number of distinct keys. Path reconstruction takes time proportional to the returned path length. Very large or deeply nested exports are limited by heap space and Jackson's nesting limit.

## Tests and CI

Run `test` for JUnit 5 unit tests or `clean verify` for the complete build. During verification, Maven generates `target/full.json` and `target/runtime.json` from this project's POM. Failsafe runs the packaged CLI in separate JVMs against both exports and checks output and exit codes. To reproduce the integration comparison, run

```sh
java -jar target/analyzer.jar compare target/runtime.json target/full.json
```

The [GitHub Actions workflow](.github/workflows/ci.yml) runs the wrapper with Temurin 21 on Windows and Linux for pushes and pull requests.
