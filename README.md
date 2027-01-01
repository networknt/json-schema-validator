[Stack Overflow](https://stackoverflow.com/questions/tagged/light-4j) |
[Google Group](https://groups.google.com/forum/#!forum/light-4j) |
[Gitter Chat](https://gitter.im/networknt/json-schema-validator) |
[Subreddit](https://www.reddit.com/r/lightapi/) |
[Youtube](https://www.youtube.com/channel/UCHCRMWJVXw8iB7zKxF55Byw) |
[Documentation](https://doc.networknt.com/library/json-schema-validator/) |
[Contribution Guide](https://doc.networknt.com/contribute/) |
[Jackson Upgrade Checks](doc/jackson-upgrade-checks.md) |

[![CI](https://github.com/networknt/json-schema-validator/actions/workflows/ci.yml/badge.svg)](https://github.com/networknt/json-schema-validator/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/com.networknt/json-schema-validator.svg)](http://search.maven.org/#search%7Cga%7C1%7Cg%3Acom.networknt%20a%3Ajson-schema-validator)
[![codecov.io](https://codecov.io/github/networknt/json-schema-validator/coverage.svg?branch=master)](https://codecov.io/github/networknt/json-schema-validator?branch=master)
[![Javadocs](http://www.javadoc.io/badge/com.networknt/json-schema-validator.svg)](https://www.javadoc.io/doc/com.networknt/json-schema-validator)

This is a Java implementation of the [JSON Schema Core Draft v4, v6, v7, v2019-09 and v2020-12](https://json-schema.org/specification) specification for JSON schema validation. This implementation supports [Customizing Dialects, Vocabularies, Keywords and Formats](doc/custom-dialect.md).

The JSON parser used is the [Jackson](https://github.com/FasterXML/jackson) parser.

[OpenAPI](doc/openapi.md) 3 request/response validation is supported with the use of the appropriate dialect.

As it is a key component in our [light-4j](https://github.com/networknt/light-4j) microservices framework to validate request/response against OpenAPI specification for [light-rest-4j](http://www.networknt.com/style/light-rest-4j/) and RPC schema for [light-hybrid-4j](http://www.networknt.com/style/light-hybrid-4j/) at runtime, performance is the most important aspect in the design.

## JSON Schema Specification compatibility

[![Supported Dialects](https://img.shields.io/endpoint?url=https%3A%2F%2Fbowtie.report%2Fbadges%2Fjava-com.networknt-json-schema-validator%2Fsupported_versions.json)](https://bowtie.report/#/implementations/java-networknt-json-schema-validator)
[![Draft 2020-12](https://img.shields.io/endpoint?url=https%3A%2F%2Fbowtie.report%2Fbadges%2Fjava-com.networknt-json-schema-validator%2Fcompliance%2Fdraft2020-12.json)](https://bowtie.report/#/dialects/draft2020-12)
[![Draft 2019-09](https://img.shields.io/endpoint?url=https%3A%2F%2Fbowtie.report%2Fbadges%2Fjava-com.networknt-json-schema-validator%2Fcompliance%2Fdraft2019-09.json)](https://bowtie.report/#/dialects/draft2019-09)
[![Draft 7](https://img.shields.io/endpoint?url=https%3A%2F%2Fbowtie.report%2Fbadges%2Fjava-com.networknt-json-schema-validator%2Fcompliance%2Fdraft7.json)](https://bowtie.report/#/dialects/draft7)
[![Draft 6](https://img.shields.io/endpoint?url=https%3A%2F%2Fbowtie.report%2Fbadges%2Fjava-com.networknt-json-schema-validator%2Fcompliance%2Fdraft6.json)](https://bowtie.report/#/dialects/draft6)
[![Draft 4](https://img.shields.io/endpoint?url=https%3A%2F%2Fbowtie.report%2Fbadges%2Fjava-com.networknt-json-schema-validator%2Fcompliance%2Fdraft4.json)](https://bowtie.report/#/dialects/draft4)

Information on the compatibility support for each version, including known issues, can be found in the [Compatibility with JSON Schema versions](doc/compatibility.md) document.

Since [Draft 2019-09](https://json-schema.org/draft/2019-09/json-schema-validation#rfc.section.7) the `format` keyword only generates annotations by default and does not generate assertions.

This behavior can be overridden to generate assertions by setting the `formatAssertionsEnabled` to `true` in `SchemaRegistryConfig` or `ExecutionConfig`.

## Upgrading to new versions

This library can contain breaking changes in `minor` version releases that may require code changes.

Information on notable or breaking changes when upgrading the library can be found in the [Upgrading to new versions](doc/upgrading.md) document.

The [Releases](https://github.com/networknt/json-schema-validator/releases) page will contain information on the latest versions.

## Comparing against other implementations

The [JSON Schema Validation Comparison](https://github.com/creek-service/json-schema-validation-comparison) project from Creek has an informative [Comparison of JVM based Schema Validation Implementations](https://www.creekservice.org/json-schema-validation-comparison/) which compares both the functional and performance characteristics of a number of different Java implementations.

- [Functional comparison](https://www.creekservice.org/json-schema-validation-comparison/functional#summary-results-table)
- [Performance comparison](https://www.creekservice.org/json-schema-validation-comparison/performance#json-schema-test-suite-benchmark)

The [Bowtie](https://github.com/bowtie-json-schema/bowtie) project has a [report](https://bowtie.report/) that compares functional characteristics of different implementations, including non-Java implementations, but does not do any performance benchmarking.

## Why this library

#### Performance

The following is the benchmark results from the [JSON Schema Validator Perftest](https://github.com/networknt/json-schema-validator-perftest) project that uses the [Java Microbenchmark Harness](https://github.com/openjdk/jmh).

Note that the benchmark results are highly dependent on the input data workloads and schemas used for the validation.

In this case this workload is using the Draft 4 specification and largely tests the performance of the evaluating the `properties` keyword. You may refer to [Results of performance comparison of JVM based JSON Schema Validation Implementations](https://www.creekservice.org/json-schema-validation-comparison/performance#json-schema-test-suite-benchmark) for benchmark results that use the [JSON Schema Test Suite](https://github.com/json-schema-org/JSON-Schema-Test-Suite).

If performance is an important consideration, the specific sample workloads should be benchmarked, as there are different performance characteristics when certain keywords are used. For instance the use of the `unevaluatedProperties` or `unevaluatedItems` keyword will trigger annotation collection in the related validators, such as the `properties` or `items` validators, and annotation collection will adversely affect performance.

Special attention should also be made for inefficient schemas using deeply nested `oneOf` or `anyOf` that do not have a condition to short-circuit the evaluation using `if` and `then`. The validator has no choice but to perform all the evaluations, and the error messages would be typically very confusing as it will return all the messages from the children.

##### NetworkNT 2.0.0

```
Benchmark                                     Mode  Cnt       Score     Error   Units
NetworkntBenchmark.basic                     thrpt   10    5297.105 ± 290.078   ops/s
NetworkntBenchmark.basic:gc.alloc.rate       thrpt   10    1618.328 ±  88.626  MB/sec
NetworkntBenchmark.basic:gc.alloc.rate.norm  thrpt   10  320360.020 ±   0.002    B/op
NetworkntBenchmark.basic:gc.count            thrpt   10     365.000            counts
NetworkntBenchmark.basic:gc.time             thrpt   10     130.000                ms
```

###### Everit 1.14.6

```
Benchmark                                     Mode  Cnt       Score     Error   Units
EveritBenchmark.basic                        thrpt   10    4615.637 ± 151.195   ops/s
EveritBenchmark.basic:gc.alloc.rate          thrpt   10    2097.810 ±  68.708  MB/sec
EveritBenchmark.basic:gc.alloc.rate.norm     thrpt   10  476592.023 ±   0.001    B/op
EveritBenchmark.basic:gc.count               thrpt   10     521.000            counts
EveritBenchmark.basic:gc.time                thrpt   10     170.000                ms
```

#### Functionality

This implementation is tested against the [JSON Schema Test Suite](https://github.com/json-schema-org/JSON-Schema-Test-Suite). As tests are continually added to the suite, these test results may not be current.

| Implementations | Overall                                                              | DRAFT_03 | DRAFT_04                                                           | DRAFT_06                                                           | DRAFT_07                                                           | DRAFT_2019_09                                                       | DRAFT_2020_12                                                       |
| --------------- | -------------------------------------------------------------------- | -------- | ------------------------------------------------------------------ | ------------------------------------------------------------------ | ------------------------------------------------------------------ | ------------------------------------------------------------------- | ------------------------------------------------------------------- |
| NetworkNt       | pass: r:4840 (100.0%) o:2421 (100.0%)<br>fail: r:0 (0.0%) o:0 (0.0%) |          | pass: r:610 (100.0%) o:255 (100.0%)<br>fail: r:0 (0.0%) o:0 (0.0%) | pass: r:829 (100.0%) o:322 (100.0%)<br>fail: r:0 (0.0%) o:0 (0.0%) | pass: r:913 (100.0%) o:554 (100.0%)<br>fail: r:0 (0.0%) o:0 (0.0%) | pass: r:1227 (100.0%) o:639 (100.0%)<br>fail: r:0 (0.0%) o:0 (0.0%) | pass: r:1261 (100.0%) o:651 (100.0%)<br>fail: r:0 (0.0%) o:0 (0.0%) |

- Note that this uses the `JoniRegularExpressionFactory` for the `pattern` and `format` `regex` tests.

#### Jackson Parser

This library uses [Jackson](https://github.com/FasterXML/jackson) which is a Java JSON parser that is widely used in other projects. If you are already using the Jackson parser in your project, it is natural to choose this library over others for schema validation.

#### YAML Support

The library works with JSON and YAML on both schema definitions and input data.

#### OpenAPI Support

The OpenAPI 3.0 specification is using JSON schema to validate the request/response. The library has support for the OpenAPI 3.0 and OpenAPI 3.1 dialects.

#### Minimal Dependencies

Following the design principle of the Light Platform, this library has minimal dependencies to ensure there are no dependency conflicts when using it.

##### Required Dependencies

The following are the dependencies that will automatically be included when this library is included.

```xml
<dependency>
    <!-- Used for logging -->
    <groupId>org.slf4j</groupId>
    <artifactId>slf4j-api</artifactId>
    <version>${version.slf4j}</version>
</dependency>

<dependency>
    <!-- Used to process JSON -->
    <groupId>com.fasterxml.jackson.core</groupId>
    <artifactId>jackson-databind</artifactId>
    <version>${version.jackson}</version>
</dependency>

<dependency>
    <!-- Used to process YAML -->
    <groupId>com.fasterxml.jackson.dataformat</groupId>
    <artifactId>jackson-dataformat-yaml</artifactId>
    <version>${version.jackson}</version>
</dependency>

<dependency>
    <!-- Used to validate RFC 3339 date and date-time -->
    <groupId>com.ethlo.time</groupId>
    <artifactId>itu</artifactId>
    <version>${version.itu}</version>
</dependency>
```

##### Optional Dependencies

The following are the optional dependencies that may be required for certain options.

These are not automatically included and setting the relevant option without adding the library will result in a `ClassNotFoundException`.

```xml
<dependency>
    <!-- Used to validate ECMA 262 regular expressions -->
    <!-- Approximately 50 MB in dependencies -->
    <!-- GraalJSRegularExpressionFactory -->
    <groupId>org.graalvm.js</groupId>
    <artifactId>js</artifactId>
    <version>${version.graaljs}</version>
</dependency>

<dependency>
    <!-- Used to validate ECMA 262 regular expressions -->
    <!-- Approximately 2 MB in dependencies -->
    <!-- JoniRegularExpressionFactory -->
    <groupId>org.jruby.joni</groupId>
    <artifactId>joni</artifactId>
    <version>${version.joni}</version>
</dependency>
```

##### Excludable Dependencies

The following are required dependencies that are automatically included, but can be explicitly excluded if they are not required.

The YAML dependency can be excluded if this is not required. Attempting to process schemas or input that are YAML will result in a `ClassNotFoundException`.

```xml
<dependency>
    <groupId>com.networknt</groupId>
    <artifactId>json-schema-validator</artifactId>
    <exclusions>
        <exclusion>
            <groupId>com.fasterxml.jackson.dataformat</groupId>
            <artifactId>jackson-dataformat-yaml</artifactId>
        </exclusion>
    </exclusions>
</dependency>
```

The `date-time` format validates the RFC 3339 `full-date "T" full-time` grammar, also accepting lowercase `t` and `z`. Seconds and a complete offset are required; a space separator, an empty fraction and trailing text are rejected. Both dependency paths accept `-00:00`, numeric offsets up to ±23:59 and fractions longer than nine digits.

The Ethlo Time dependency can be excluded if less accurate leap-second validation is acceptable. With Ethlo present, a leap second must pass Ethlo's historical table check for its UTC date. Without Ethlo, leap seconds are accepted only at the end of June 30 or December 31 in UTC, without checking whether one was actually inserted on that date. The written offset can move a leap second onto a different local date; validation checks the corresponding UTC date. These checks validate the string without changing the instance value.

Space-separated values and offset-less leap-second strings such as `2016-12-31T23:59:60` were previously accepted with Ethlo and are now rejected. These are breaking validation changes. See the [date-time compatibility notes](doc/compatibility.md#rfc-3339-date-time-boundaries) for migration guidance and the historical leap-table differences that remain.

```xml
<dependency>
    <groupId>com.networknt</groupId>
    <artifactId>json-schema-validator</artifactId>
    <exclusions>
        <exclusion>
            <groupId>com.ethlo.time</groupId>
            <artifactId>itu</artifactId>
        </exclusion>
    </exclusions>
</dependency>
```

#### Community

This library is very active with a lot of contributors. New features and bug fixes are handled quickly by the team members. Because it is an essential dependency of the [light-4j](https://github.com/networknt/light-4j) framework in the same GitHub organization, it will be evolved and maintained along with the framework.

## Prerequisite

The library supports Java 8 and up. If you want to build from the source code, you need to install JDK 8 locally. To support multiple version of JDK, you can use [SDKMAN](https://www.networknt.com/tool/sdk/)

## Usage

### Adding the dependency

The `json-schema-validator` package is published to Maven Central and is available in two major release lines, depending on your Java and Jackson versions:

- **2.x.x** — Compatible with **Java 8+** and **Jackson 2.x**
- **3.x.x** — Compatible with **Java 17+** and **Jackson 3.x**

#### Maven:

**Jackson 2 (Java 8+)**

```xml
<dependency>
    <groupId>com.networknt</groupId>
    <artifactId>json-schema-validator</artifactId>
    <version>2.0.4</version>
</dependency>
```


**Jackson 3 (Java 17+)**

```xml
<dependency>
    <groupId>com.networknt</groupId>
    <artifactId>json-schema-validator</artifactId>
    <version>3.1.0</version>
</dependency>
```

#### Gradle:


**Jackson 2 (Java 8+)**


```java
dependencies {
    implementation(group: 'com.networknt', name: 'json-schema-validator', version: '2.0.4');
}
```


**Jackson 3 (Java 17+)**


```java
dependencies {
    implementation(group: 'com.networknt', name: 'json-schema-validator', version: '3.1.0');
}
```


### Validating inputs against a schema

The following example demonstrates how inputs are validated against a schema. It comprises the following steps.

- Creating a configuration for controlling validator behavior.
- Creating a schema registry with the default schema dialect and how the schemas can be retrieved.
  - Configuring mapping the `$id` to a retrieval IRI using `schemaIdResolvers`.
  - Configuring how the schemas are loaded using the retrieval IRI.
    For instance a `Map<String, String> schemas` containing a mapping of retrieval URI to schema data as a `String` can by configured using `builder.schemas(schemas)`. This also accepts a `Function<String, String> schemaRetrievalFunction`.
- Loading a schema from a schema location.
- Using the schema to validate the data along with setting any execution specific configuration like for instance the locale or whether format assertions are enabled.

```java
/*
 * The SchemaRegistryConfig can be optionally used to configure certain aspects
 * of how the validation is performed.
 *
 * By default the JDK regular expression implementation which is not ECMA 262
 * compliant is used. The GraalJSRegularExpressionFactory.getInstance() offers
 * the best compliance followed by JoniRegularExpressionFactory.getInstance()
 * but both require additional optional dependencies.
 */
SchemaRegistryConfig schemaRegistryConfig = SchemaRegistryConfig.builder()
        .regularExpressionFactory(JoniRegularExpressionFactory.getInstance()).build();

/*
 * This creates a schema registry that supports all the standard dialects for
 * cross-dialect validation and will use Draft 2020-12 as the default if $schema
 * is not specified in the schema data. If $schema is specified in the schema
 * data then that schema dialect will be used instead and this version is
 * ignored.
 */
SchemaRegistry schemaRegistry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
        builder -> builder.schemaRegistryConfig(schemaRegistryConfig)
                /*
                 * This creates a mapping from $id which starts with
                 * https://www.example.org/schema to the retrieval IRI classpath:schema.
                 */
                .schemaIdResolvers(schemaIdResolvers -> schemaIdResolvers
                        .mapPrefix("https://www.example.com/schema", "classpath:schema")));

/*
 * Due to the mapping the schema will be retrieved from the classpath at
 * classpath:schema/example-main.json. If the schema data does not specify an
 * $id the absolute IRI of the schema location will be used as the $id. If the
 * schema data does not specify a dialect using $schema the default dialect
 * specified when creating the schema registry.
 */
Schema schema = schemaRegistry.getSchema(SchemaLocation.of("https://www.example.com/schema/example-main.json"));
String input = "{\r\n"
 + "  \"main\": {\r\n"
 + "    \"common\": {\r\n"
 + "      \"field\": \"invalidfield\"\r\n"
 + "    }\r\n"
 + "  }\r\n"
 + "}";

List<Error> errors = schema.validate(input, InputFormat.JSON, executionContext -> {
    /*
     * By default since Draft 2019-09 the format keyword only generates annotations
     * and not assertions.
     */
    executionContext.executionConfig(executionConfig -> executionConfig.formatAssertionsEnabled(true));
});
```

### Loading schemas from other locations

`SchemaLoader.builder().fetchRemoteResources().build()` and `SchemaLoader.getRemoteFetcher()` enable
an HTTP and HTTPS fallback after schema ID mapping, classpath lookup and explicitly configured loaders.
If you previously relied on this fallback for local files, register a loader for the files you trust.
For example, the following loader serves one known file without enabling network access.

```java
Path schemaFile = Path.of("schemas", "common.json").toAbsolutePath();
String schemaId = schemaFile.toUri().toString();
SchemaLoader loader = SchemaLoader.builder()
        .resourceLoaders(loaders -> loaders.add(iri -> schemaId.equals(iri.toString())
                ? () -> Files.newInputStream(schemaFile) : null))
        .build();
```

An explicitly registered `IriResourceLoader` supports all URL protocols available in the runtime.
Use it only with trusted resource locations.

### Validating a schema against a meta-schema

The following example demonstrates how a schema is validated against a meta-schema of a dialect.

This is actually the same as validating inputs against a schema except in this case the input is the schema and the schema used is the meta-schema.

Note that the meta-schemas for Draft 4, Draft 6, Draft 7, Draft 201
9-09 and Draft 2020-12 are bundled with the library and these classpath resources will be used by default.

```java
SchemaRegistry schemaRegistry = SchemaRegistry.withDialect(Dialects.getDraft202012());
/*
 * Due to the mapping the meta-schema for the dialect will be retrieved from the
 * classpath at classpath:draft/2020-12/schema.
 */
Schema schema = schemaRegistry.getSchema(SchemaLocation.of(Dialects.getDraft202012().getId()));
String input = "{\r\n"
    + "  \"type\": \"object\",\r\n"
    + "  \"properties\": {\r\n"
    + "    \"key\": {\r\n"
    + "      \"title\" : \"My key\",\r\n"
    + "      \"type\": \"invalidtype\"\r\n"
    + "    }\r\n"
    + "  }\r\n"
    + "}";
List<Error> errors = schema.validate(input, InputFormat.JSON, executionContext -> {
    /*
     * By default since Draft 2019-09 the format keyword only generates annotations
     * and not assertions.
     */
    executionContext.executionConfig(executionConfig -> executionConfig.formatAssertionsEnabled(true));
});
```

### Require schema dialect to be specified

The specification allows for the `$schema` keyword not to be specified, in which case the schema will default to the default dialect specified.

The following example creates a `SchemaRegistry` that does not specify a default dialect and will throw a `MissingSchemaKeywordException` if the schema does not specify a dialect using the `$schema` keyword.

```java
SchemaRegistry registry = SchemaRegistry.withDefaultDialectId(null);
```

### Results and output formats

#### Results

The following types of results are generated by the library.

| Type        | Description                                                                                                                                                                                                                                                                                                                                                                                                                  |
| ----------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Assertions  | Validation errors generated by an assertion keyword on a particular input data instance. This is generally described in an `Error` or in a `OutputUnit`. Note that since Draft 2019-09 the `format` keyword no longer generates assertions by default and instead generates only annotations unless configured otherwise using a configuration option or by using a dialect that uses the appropriate vocabulary.            |
| Annotations | Additional information generated by an annotation keyword for a particular input data instance. This is generally described in a `OutputUnit`. Annotation collection and reporting is turned off by default. Annotations required by keywords such as `unevaluatedProperties` or `unevaluatedItems` are always collected for evaluation purposes and cannot be disabled but will not be reported unless configured to do so. |

The following information is used to describe both types of results.

| Type              | Description                                                                                                                                                                                                   |
| ----------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Evaluation Path   | This is the set of keys from the root through which evaluation passes to reach the schema for evaluating the instance. This includes `$ref` and `$dynamicRef`. eg. `/properties/bar/$ref/properties/bar-prop` |
| Schema Location   | This is the canonical IRI of the schema plus the JSON pointer fragment to the schema that was used for evaluating the instance. eg. `https://json-schema.org/schemas/example#/$defs/bar/properties/bar-prop`  |
| Instance Location | This is the JSON pointer fragment to the instance data that was being evaluated. eg. `/bar/bar-prop`                                                                                                          |

Assertions contains the following additional information

| Type          | Description                                                                                                                                                                                                                                                                                                                   |
| ------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Message       | The validation error message.                                                                                                                                                                                                                                                                                                 |
| Message Key   | The message key used for generating the message for localization.                                                                                                                                                                                                                                                             |
| Arguments     | The arguments used for generating the message.                                                                                                                                                                                                                                                                                |
| Keyword       | The keyword that generated the message.                                                                                                                                                                                                                                                                                       |
| Schema Node   | The `JsonNode` pointed to by the Schema Location. This is the schema data that caused the input data to fail. It is possible to get the location information by configuring the `SchemaRegistry` with a `NodeReader` that uses the `LocationJsonNodeFactoryFactory` and using `JsonNodes.tokenStreamLocationOf(schemaNode)`. |
| Instance Node | The `JsonNode` pointed to by the Instance Location. This is the input data that failed validation. It is possible to get the location information by configuring the `SchemaRegistry` with a `NodeReader` that uses the `LocationJsonNodeFactoryFactory` and using `JsonNodes.tokenStreamLocationOf(instanceNode)`.          |
| Error         | The error.                                                                                                                                                                                                                                                                                                                    |
| Details       | Additional details that can be set by custom keyword validator implementations. The library will set the `property` and `index` details for certain errors. For instance the `required` keyword will set the `property`. Note that this is not part of the instance location as that points to the instance node.             |

Annotations contains the following additional information

| Type  | Description                    |
| ----- | ------------------------------ |
| Value | The annotation value generated |

##### Line and Column Information

The library can be configured to store line and column information in the `JsonNode` instances for the instance and schema nodes. This will adversely affect performance and is not configured by default.

This is done by configuring a `NodeReader` that uses the `LocationJsonNodeFactoryFactory` on the `SchemaRegistry`. The `JsonLocation` information can then be retrieved using `JsonNodes.tokenStreamLocationOf(jsonNode)`.

```java
String schemaData = "{\r\n"
                + "  \"$id\": \"https://schema/myschema\",\r\n"
                + "  \"properties\": {\r\n"
                + "    \"startDate\": {\r\n"
                + "      \"format\": \"date\",\r\n"
                + "      \"minLength\": 6\r\n"
                + "    }\r\n"
                + "  }\r\n"
                + "}";
String inputData = "{\r\n"
                + "  \"startDate\": \"1\"\r\n"
                + "}";
SchemaRegistry schemaRegistry = SchemaRegistry.withDialect(Dialects.getDraft202012(),
        builder -> builder.nodeReader(nodeReader -> nodeReader.locationAware()));

Schema schema = schemaRegistry.getSchema(schemaData, InputFormat.JSON);
List<Error> errors = schema.validate(inputData, InputFormat.JSON, executionContext -> {
    executionContext.executionConfig(executionConfig -> executionConfig.formatAssertionsEnabled(true));
});
Error format = errors.get(0);
JsonLocation formatInstanceNodeTokenLocation = JsonNodes.tokenStreamLocationOf(format.getInstanceNode());
JsonLocation formatSchemaNodeTokenLocation = JsonNodes.tokenStreamLocationOf(format.getSchemaNode());
Error minLength = errors.get(1);
JsonLocation minLengthInstanceNodeTokenLocation = JsonNodes.tokenStreamLocationOf(minLength.getInstanceNode());
JsonLocation minLengthSchemaNodeTokenLocation = JsonNodes.tokenStreamLocationOf(minLength.getSchemaNode());

assertEquals("format", format.getKeyword());
assertEquals("date", format.getSchemaNode().asString());
assertEquals(5, formatSchemaNodeTokenLocation.getLineNr());
assertEquals(17, formatSchemaNodeTokenLocation.getColumnNr());
assertEquals("1", format.getInstanceNode().asString());
assertEquals(2, formatInstanceNodeTokenLocation.getLineNr());
assertEquals(16, formatInstanceNodeTokenLocation.getColumnNr());
assertEquals("minLength", minLength.getKeyword());
assertEquals("6", minLength.getSchemaNode().asString());
assertEquals(6, minLengthSchemaNodeTokenLocation.getLineNr());
assertEquals(20, minLengthSchemaNodeTokenLocation.getColumnNr());
assertEquals("1", minLength.getInstanceNode().asString());
assertEquals(2, minLengthInstanceNodeTokenLocation.getLineNr());
assertEquals(16, minLengthInstanceNodeTokenLocation.getColumnNr());
assertEquals(16, minLengthInstanceNodeTokenLocation.getColumnNr());
```

#### Output formats

This library implements the Flag, List and Hierarchical output formats defined in the [Specification for Machine-Readable Output for JSON Schema Validation and Annotation](https://github.com/json-schema-org/json-schema-spec/blob/8270653a9f59fadd2df0d789f22d486254505bbe/jsonschema-validation-output-machines.md).

The List and Hierarchical output formats are particularly helpful for understanding how the system arrived at a particular result.

| Output Format | Description                                                                                                                                                                                                                                     |
| ------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Default       | Generates the list of assertions.                                                                                                                                                                                                               |
| Boolean       | Returns `true` if the validation is successful. Note that the fail fast option is turned on by default for this output format.                                                                                                                  |
| Flag          | Returns an `OutputFlag` object with `valid` having `true` if the validation is successful. Note that the fail fast option is turned on by default for this output format.                                                                       |
| List          | Returns an `OutputUnit` object with `details` with a list of `OutputUnit` objects with the assertions and annotations. Note that annotations are not collected by default and it has to be enabled as it will impact performance.               |
| Hierarchical  | Returns an `OutputUnit` object with a hierarchy of `OutputUnit` objects for the evaluation path with the assertions and annotations. Note that annotations are not collected by default and it has to be enabled as it will impact performance. |

The following example shows how to generate the hierarchical output format with annotation collection and reporting turned on and format assertions turned on.

```java
SchemaRegistry schemaRegistry = SchemaRegistry.withDialect(Dialects.getDraft202012());
Schema schema = schemaRegistry.getSchema(SchemaLocation.of("https://json-schema.org/schemas/example"));

OutputUnit outputUnit = schema.validate(inputData, InputFormat.JSON, OutputFormat.HIERARCHICAL, executionContext -> {
    executionContext.executionConfig(executionConfig -> executionConfig
            .annotationCollectionEnabled(true)
            .annotationCollectionFilter(keyword -> true)
            .formatAssertionsEnabled(true));
});
```

The following is sample output from the Hierarchical format.

```json
{
  "valid": false,
  "evaluationPath": "",
  "schemaLocation": "https://json-schema.org/schemas/example#",
  "instanceLocation": "",
  "droppedAnnotations": {
    "properties": ["foo", "bar"],
    "title": "root"
  },
  "details": [
    {
      "valid": false,
      "evaluationPath": "/properties/foo/allOf/0",
      "schemaLocation": "https://json-schema.org/schemas/example#/properties/foo/allOf/0",
      "instanceLocation": "/foo",
      "errors": {
        "required": "required property 'unspecified-prop' not found"
      }
    },
    {
      "valid": false,
      "evaluationPath": "/properties/foo/allOf/1",
      "schemaLocation": "https://json-schema.org/schemas/example#/properties/foo/allOf/1",
      "instanceLocation": "/foo",
      "droppedAnnotations": {
        "properties": ["foo-prop"],
        "title": "foo-title",
        "additionalProperties": ["foo-prop", "other-prop"]
      },
      "details": [
        {
          "valid": false,
          "evaluationPath": "/properties/foo/allOf/1/properties/foo-prop",
          "schemaLocation": "https://json-schema.org/schemas/example#/properties/foo/allOf/1/properties/foo-prop",
          "instanceLocation": "/foo/foo-prop",
          "errors": {
            "const": "must be a constant value 1"
          },
          "droppedAnnotations": {
            "title": "foo-prop-title"
          }
        }
      ]
    },
    {
      "valid": false,
      "evaluationPath": "/properties/bar/$ref",
      "schemaLocation": "https://json-schema.org/schemas/example#/$defs/bar",
      "instanceLocation": "/bar",
      "droppedAnnotations": {
        "properties": ["bar-prop"],
        "title": "bar-title"
      },
      "details": [
        {
          "valid": false,
          "evaluationPath": "/properties/bar/$ref/properties/bar-prop",
          "schemaLocation": "https://json-schema.org/schemas/example#/$defs/bar/properties/bar-prop",
          "instanceLocation": "/bar/bar-prop",
          "errors": {
            "minimum": "must have a minimum value of 10"
          },
          "droppedAnnotations": {
            "title": "bar-prop-title"
          }
        }
      ]
    }
  ]
}
```

## Configuration

### Execution Configuration

| Name                          | Description                                                                                                                                                                                                                     | Default Value         |
| ----------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------- |
| `annotationCollectionEnabled` | Controls whether annotations are collected during processing. Note that collecting annotations will adversely affect performance.                                                                                               | `false`               |
| `annotationCollectionFilter`  | The predicate used to control which keyword to collect and report annotations for. This requires `annotationCollectionEnabled` to be `true`.                                                                                    | `keyword -> false`    |
| `locale`                      | The locale to use for generating messages in `Error`. Note that this value is copied from `SchemaRegistryConfig` for each execution.                                                                                            | `Locale.getDefault()` |
| `failFast`                    | Whether to return failure immediately when an assertion is generated. Note that this value is copied from `SchemaRegistryConfig` for each execution but is automatically set to `true` for the Boolean and Flag output formats. | `false`               |
| `formatAssertionsEnabled`     | The default is to generate format assertions from Draft 4 to Draft 7 and to only generate annotations from Draft 2019-09. Setting to `true` or `false` will override the default behavior.                                      | `null`                |
| `readOnly` | When enabled, rejects supplied properties marked `readOnly: true` and permits their omission from `required`, `dependentRequired` and array-valued `dependencies`. | `null` |
| `writeOnly` | When enabled, rejects supplied properties marked `writeOnly: true` and permits their omission from `required`, `dependentRequired` and array-valued `dependencies`. | `null` |
| `maxEvaluationSteps`          | Maximum admitted schema-entry and keyword-dispatch steps per validation or walk execution. Zero means unlimited; negative values are rejected. See [Validation execution limits](doc/validation-execution-limits.md). | `0` |
| `maxEvaluationDepth`          | Maximum simultaneously active schema evaluation frames, including the root, references, and schema wrappers. Zero means unlimited; negative values are rejected. | `0` |
| `maxErrors`                   | Maximum reported errors. Discarded branch errors do not count. The next reported error aborts with `ValidationLimitExceededException` (`LimitKind.ERRORS`). Zero means unlimited. Negative values are rejected. | `0` |

Collecting annotations reports the schema values of `readOnly` and `writeOnly` independently of the execution policies.
When a policy is enabled, only the boolean `false` disables its assertion, even if the schema uses a non-boolean value.
The read-only and write-only policies follow `$ref` and `allOf` on the object and its properties.
Branches of `anyOf`, schema dependencies and selected `then` or `else` branches inherit restrictions from the same object.
A restriction in another alternative does not apply. The `if` condition, `not` and `oneOf` branches still test property presence without inheriting outer exemptions.
For example, if `oneOf` requires either a read-only `id` or a `name`, sending just `name` matches exactly one branch.
A branch that requires `id` still needs it even if it is the only viable branch.

For compatibility, `required` also honors direct property flags in Draft 4 and 6 and beside `$ref` in Draft 7 and OpenAPI 3.0.
With `preloadSchema(false)`, checking a missing property can load a referenced schema. If resolution fails, that reference grants no exemption.
When the property is supplied, normal reference errors still apply.

### Schema Registry Configuration

| Name                         | Description                                                                                                                                                                                                                                       | Default Value                               |
| ---------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------- |
| `cacheRefs`                  | Whether the schemas loaded from refs will be cached and reused for subsequent runs. Setting this to `false` will affect performance.                                                                                                              | `true`                                      |
| `errorMessageKeyword`        | The keyword to use for custom error messages in the schema. If not set this features is disabled. This is typically set to `errorMessage` or `message`.                                                                                           | `null`                                      |
| `executionContextCustomizer` | This can be used to customize the `ExecutionContext` generated by the `Schema` for each validation run.                                                                                                                                           | `null`                                      |
| `failFast`                   | Whether to return failure immediately when an assertion is generated.                                                                                                                                                                             | `false`                                     |
| `formatAssertionsEnabled`    | The default is to generate format assertions from Draft 4 to Draft 7 and to only generate annotations from Draft 2019-09. Setting to `true` or `false` will override the default behavior.                                                        | `null`                                      |
| `locale`                     | The locale to use for generating messages in `Error`.                                                                                                                                                                                             | `Locale.getDefault()`                       |
| `losslessNarrowing`          | Whether lossless narrowing is used for the `type` keyword. Since Draft 6 a value of `1.0` is interpreted as an integer whether or not this is enabled.                                                                                            | `false`                                     |
| `messageSource`              | This is used to retrieve the locale specific messages.                                                                                                                                                                                            | `DefaultMessageSource.getInstance()`        |
| `pathType`                   | The path type to use for reporting the instance location and evaluation path. Set to `PathType.JSON_PATH` to use JSON Path.                                                                                                                       | `PathType.JSON_POINTER`                     |
| `preloadSchema`              | Whether the schema will be preloaded before processing any input. This will use memory but the execution of the validation will be faster.                                                                                                        | `true`                                      |
| `regularExpressionFactory`   | The factory to use to create regular expressions for instance `JoniRegularExpressionFactory` or `GraalJSRegularExpressionFactory`. This requires the dependency to be manually added to the project or a `ClassNotFoundException` will be thrown. | `JDKRegularExpressionFactory.getInstance()` |
| `schemaIdValidator`          | This is used to customize how the `$id` values are validated. Note that the default implementation allows non-empty fragments where no base IRI is specified and also allows non-absolute IRI `$id` values in the root schema.                    | `JsonSchemaIdValidator.DEFAULT`             |
| `strict`                     | This is set whether keywords are strict in their validation. What this does depends on the individual validators.                                                                                                                                 |                                             |
| `typeLoose`                  | Whether types are interpreted in a loose manner. If set to true, a single value can be interpreted as a size 1 array. Strings may also be interpreted as number, integer or boolean.                                                              | `false`                                     |

### Walk Configuration

| Name                         | Description                                                                                 | Default Value                                         |
| ---------------------------- | ------------------------------------------------------------------------------------------- | ----------------------------------------------------- |
| `applyDefaultsStrategy`      | The strategy for applying defaults when walking when missing or null nodes are encountered. | `ApplyDefaultsStrategy.EMPTY_APPLY_DEFAULTS_STRATEGY` |
| `keywordWalkHandler`         | The `WalkHandler` triggered for keywords.                                                   | `NoOpWalkHandler.getInstance()`                       |
| `propertyWalkHandler`        | The `WalkHandler` triggered for properties.                                                 | `NoOpWalkHandler.getInstance()`                       |
| `itemWalkHandler`            | The `WalkHandler` triggered for items.                                                      | `NoOpWalkHandler.getInstance()`                       |

## Performance Considerations

Special attention should be made for inefficient schemas using deeply nested `oneOf` or `anyOf` that do not have a condition to short-circuit the evaluation using `if` and `then`. The validator has no choice but to perform all the evaluations, and the error messages would be typically very confusing as it will return all the messages from the children.

Instances for `SchemaRegistry` and the `Schema` created from it are designed to be thread-safe provided its configuration is not modified and should be cached and reused. Not reusing the `Schema` means that the schema data needs to be repeated parsed with validator instances created and references resolved. When references are resolved, the validators created will be cached.

Collecting annotations will adversely affect validation performance.

The earlier draft specifications contain less keywords that can potentially impact performance. For instance the use of the `unevaluatedProperties` or `unevaluatedItems` keyword will trigger annotation collection in the related validators, such as the `properties` or `items` validators.

This does not mean that using a schema with a later draft specification will automatically cause a performance impact. For instance, the `properties` validator will perform checks to determine if annotations need to be collected, and checks if the dialect contains the `unevaluatedProperties` keyword and whether the `unevaluatedProperties` keyword exists adjacent the evaluation path.

## Security Considerations

The library assumes that the schemas being loaded are trusted. This security model assumes the use case where the schemas are bundled with the application on the classpath.

| Issue               | Description                                                                                                                                                                                                | Mitigation                                                                                                                                                                     |
| ------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Schema Loading      | The default loader uses classpath resources. Remote fetching is disabled by default.                                                                                                               | The `SchemaLoader` can be configured to block or allow certain IRIs for schema retrieval. The predicates also apply to each redirect target that `IriResourceLoader` follows, but not to one followed by a subclass of `IriResourceLoader` or by another `ResourceLoader`: such a loader must apply the policy itself, for example by passing it to the `IriResourceLoader(Predicate<AbsoluteIri>)` constructor. A prefix check should end with `/`, since `http://example.com` is also a prefix of `http://example.com.evil/`. |
| Schema Caching      | The library by default preloads and caches references when loading schemas.                                                                                                                                | Set `cacheRefs` option in `SchemaRegistryConfig` to false.                                                                                                                     |
| Regular Expressions | The library does not validate if a given regular expression is susceptible to denial of service ([ReDoS](https://owasp.org/www-community/attacks/Regular_expression_Denial_of_Service_-_ReDoS)).           | An `AllowRegularExpressionFactory` can be configured to perform validation on the regular expressions that are allowed.                                                        |
| Validation Errors   | The library by default attempts to return all validation errors. The use of applicators such as `allOf` with a large number of schemas may result in a large number of validation errors taking up memory. | `failFast`, `OutputFormat.BOOLEAN`, and `OutputFormat.FLAG` can reduce work in some cases, but do not bound validation work or internal error allocation. See [Recursive applicators](#recursive-applicators). |

### Recursive applicators

Overlapping alternatives in recursive `anyOf` or `oneOf` schemas can evaluate the same instance location repeatedly through different evaluation paths. This can cause exponential validation work and error allocation, even for a small instance and a fixed, trusted schema. See [issue #1276](https://github.com/networknt/json-schema-validator/issues/1276).

For example, both alternatives below recursively validate the same array items:

```json
{
  "$ref": "#/$defs/n",
  "$defs": {
    "n": {
      "anyOf": [
        { "type": "array", "items": { "$ref": "#/$defs/n" }, "minItems": 0 },
        { "type": "array", "items": { "$ref": "#/$defs/n" }, "maxItems": 99 }
      ]
    }
  }
}
```

An instance consisting of `"x"` wrapped in eight nested arrays is only 19 bytes, but currently produces 512 errors. Each additional array level doubles that count. The errors have different evaluation paths but only two distinct schema-location/instance-location pairs.

`failFast` is suspended while alternatives are evaluated: a failing alternative does not by itself mean that `anyOf` or `oneOf` fails. `OutputFormat.BOOLEAN` and `OutputFormat.FLAG` still accumulate errors internally before formatting the result, so these options do not prevent this growth. `cacheRefs` caches referenced schemas, not validation results, and does not address it either.

For applications processing untrusted instances, configure `maxEvaluationSteps`, `maxEvaluationDepth`, and `maxErrors` using the registry's `executionContextCustomizer` or a per-call customizer. All default to unlimited. Exhaustion throws `ValidationLimitExceededException` in every output format and when walking, including without validation; it does not mean the instance is invalid. Retry requires a fresh execution context. See [Validation execution limits](doc/validation-execution-limits.md) for configuration and handling.

These limits contain repeated expansion but do not eliminate exponential evaluation or interrupt work inside a keyword, such as a large collection scan, regular expression, remote retrieval, or application callback. Review recursive schemas for overlapping alternatives and simplify shared constraints where semantics permit. Apply input nesting limits before validation and use isolated workers where hard resource guarantees are required. Input byte limits alone may still admit costly instances; increasing the heap does not resolve the exponential growth.

## [Quick Start](doc/quickstart.md)

## [Customizing Schema Retrieval](doc/schema-retrieval.md)

## [Customizing Dialects, Vocabularies, Keywords and Formats](doc/custom-dialect.md)

## [OpenAPI Specification](doc/openapi.md)

## [Schema Walkers](doc/walkers.md)

## [Regular Expressions](doc/ecma-262.md)

## [Error Reference](doc/error-reference.md)

## [Custom Error Messages](doc/error-message.md)

## [Multiple Language](doc/multiple-language.md)

## [MetaSchema Validation](doc/metaschema-validation.md)

## Projects

The [light-rest-4j](https://github.com/networknt/light-rest-4j), [light-graphql-4j](https://github.com/networknt/light-graphql-4j) and [light-hybrid-4j](https://github.com/networknt/light-hybrid-4j) use this library to validate the request and response based on the specifications. If you are using other frameworks like Spring Boot, you can use the [OpenApiValidator](https://github.com/mservicetech/openapi-schema-validation), a generic OpenAPI 3.0 validator based on the OpenAPI 3.0 specification.

If you have a project using this library, please submit a PR to add your project below.

- [mpenet/legba](https://github.com/mpenet/legba/) - OpenAPI service library for clojure, adhering to the [RING spec](https://github.com/ring-clojure/ring)

## Contributors

Thanks to the following people who have contributed to this project. If you are using this library, please consider to be a sponsor for one of the contributors.

[@stevehu](https://github.com/sponsors/stevehu)

[@justin-tay](https://github.com/justin-tay)

[@fdutton](https://github.com/fdutton)

[@prashanth-chaitanya](https://github.com/prashanth-chaitanya)

[@BalloonWen](https://github.com/BalloonWen)

[@jiachen1120](https://github.com/jiachen1120)

[@valfirst](https://github.com/valfirst)

[@ddobrin](https://github.com/ddobrin)

[@eskabetxe](https://github.com/eskabetxe)

[@ehrmann](https://github.com/ehrmann)

[@prashanthjos](https://github.com/prashanthjos)

[@Subhajitdas298](https://github.com/Subhajitdas298)

[@FWiesner](https://github.com/FWiesner)

[@jawaff](https://github.com/jawaff)

[@aznan2](https://github.com/aznan2)

[@rhwood](https://github.com/rhwood)

For all contributors, please visit https://github.com/networknt/json-schema-validator/graphs/contributors

If you are a contributor, please join the [GitHub Sponsors](https://github.com/sponsors) and switch the link to your sponsors dashboard via a PR.

## Sponsors

### Individual Sponsors

### Corporation Sponsors
