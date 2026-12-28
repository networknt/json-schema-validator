/*
 * Copyright (c) 2024 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.networknt.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.keyword.MultipleOfValidator;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.path.PathType;
import com.networknt.schema.serialization.NodeReader;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.BigIntegerNode;
import com.fasterxml.jackson.databind.node.DecimalNode;
import com.fasterxml.jackson.databind.node.DoubleNode;
import com.fasterxml.jackson.databind.node.FloatNode;
import com.fasterxml.jackson.databind.node.IntNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.LongNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;

/**
 * Test MultipleOfValidator validator.
 */
class MultipleOfValidatorTest {
    String schemaData = "{" +
            "  \"type\": \"object\"," +
            "  \"properties\": {" +
            "    \"value1\": {" +
            "      \"type\": \"number\"," +
            "      \"multipleOf\": 0.01" +
            "    }," +
            "    \"value2\": {" +
            "      \"type\": \"number\"," +
            "      \"multipleOf\": 0.01" +
            "    }," +
            "    \"value3\": {" +
            "      \"type\": \"number\"," +
            "      \"multipleOf\": 0.01" +
            "    }" +
            "  }" +
            "}";

    @Test
    void test() {
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);
        String inputData = "{\"value1\":123.892,\"value2\":123456.2934,\"value3\":123.123}";
        String validData = "{\"value1\":123.89,\"value2\":123456,\"value3\":123.010}";
        
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertEquals(3, messages.size());
        assertEquals(3, messages.stream().filter(m -> "multipleOf".equals(m.getKeyword())).count());
        
        messages = schema.validate(validData, InputFormat.JSON);
        assertEquals(0, messages.size());
    }

    @Test
    void testTypeLoose() {
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);
        
        String inputData = "{\"value1\":\"123.892\",\"value2\":\"123456.2934\",\"value3\":123.123}";
        String validTypeLooseInputData = "{\"value1\":\"123.89\",\"value2\":\"123456.29\",\"value3\":123.12}";
        
        // Without type loose this has 2 type and 1 multipleOf errors
        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertEquals(3, messages.size());
        assertEquals(2, messages.stream().filter(m -> "type".equals(m.getKeyword())).count());
        assertEquals(1, messages.stream().filter(m -> "multipleOf".equals(m.getKeyword())).count());
        
        // 2 type errors
        messages = schema.validate(validTypeLooseInputData, InputFormat.JSON);
        assertEquals(2, messages.size());
        assertEquals(2, messages.stream().filter(m -> "type".equals(m.getKeyword())).count());
        
        // With type loose this has 3 multipleOf errors
        SchemaRegistryConfig config = SchemaRegistryConfig.builder().typeLoose(true).build();
        factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12, builder -> builder.schemaRegistryConfig(config));
        Schema typeLoose = factory.getSchema(schemaData);
        messages = typeLoose.validate(inputData, InputFormat.JSON);
        assertEquals(3, messages.size());
        assertEquals(3, messages.stream().filter(m -> "multipleOf".equals(m.getKeyword())).count());
        
        // No errors
        messages = typeLoose.validate(validTypeLooseInputData, InputFormat.JSON);
        assertEquals(0, messages.size());
    }

    @Test
    void messageFormatPrecision() {
        String schemaData = "{ \"type\": \"object\", \"properties\": { \"value1\": { \"type\": \"number\", \"multipleOf\": 0.00001 } } }";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);
        String inputData = "{\"value1\":123.000001}";

        List<Error> messages = schema.validate(inputData, InputFormat.JSON);
        assertEquals("must be multiple of 0.00001", messages.get(0).getMessage());
    }

    @ParameterizedTest
    @CsvSource({
            "2, 9007199254740993, 1",
            "3, 9007199254740993, 0",
            "2, -9007199254740993, 1",
            "2, 9223372036854775809, 1",
            "2, 9007199254740992, 0",
            "2, 9007199254740994, 0",
            "2, 9223372036854775810, 0",
            "9007199254740993, 9007199254740992, 1",
            "9007199254740993, 9007199254740993, 0",
            "9007199254740993, 18014398509481986, 0",
            "9223372036854775809, 9223372036854775808, 1",
            "9223372036854775809, 9223372036854775809, 0"
    })
    void largeIntegers(String divisor, String dividend, int expectedErrors) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":" + divisor + "}");
        assertEquals(expectedErrors, schema.validate(dividend, InputFormat.JSON).size());
    }

    @ParameterizedTest
    @CsvSource({
            "9007199254740993, 9007199254740993.0, 0",
            "9007199254740993.0, 9007199254740993, 0",
            "9007199254740993, 18014398509481986.0, 0",
            "9007199254740993.0, 18014398509481986, 0",
            "9007199254740993, -9007199254740993.0, 0",
            "9007199254740993.0, -9007199254740993, 0",
            "-9007199254740993, 9007199254740993.0, 0",
            "-9007199254740993.0, 9007199254740993, 0",
            "9007199254740993, 9007199254740996.0, 1",
            "9007199254740993.0, 9007199254740996, 1",
            "9007199254740993, 0.0, 0",
            "9007199254740993.0, 0, 0",
            "3, 3.0, 0",
            "3.0, 3, 0",
            "3, 4.0, 1",
            "3.0, 4, 1",
            "3, 3.0000000000000004, 1",
            "3.0000000000000004, 3, 1"
    })
    void mixedFloatingPointOperandsUseExactIntegralValues(String divisor, String dividend, int expectedErrors) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":" + divisor + "}");
        assertEquals(expectedErrors, schema.validate(dividend, InputFormat.JSON).size());
    }

    @Test
    void mixedFloatingPointOperandsDoNotRoundIntegralValues() {
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        // The exact integer is no longer rounded to match the floating-point operand.
        assertEquals(1, registry.getSchema("{\"multipleOf\":2.0}")
                .validate("9007199254740993", InputFormat.JSON).size());
        assertEquals(1, registry.getSchema("{\"multipleOf\":9007199254740993}")
                .validate("9007199254740992.0", InputFormat.JSON).size());
    }

    @Test
    void mixedFloatNodesUseExactIntegralValues() {
        long value = 9007199254740993L;
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        assertEquals(1, registry.getSchema("{\"multipleOf\":" + value + "}")
                .validate(FloatNode.valueOf((float) value)).size());
        ObjectNode schemaNode = JsonNodeFactory.instance.objectNode();
        schemaNode.set("multipleOf", FloatNode.valueOf((float) value));
        assertEquals(1, registry.getSchema(schemaNode).validate(LongNode.valueOf(value)).size());
    }

    @ParameterizedTest
    @CsvSource({
            "0.1, 0.3, 0",
            "0.1, 0.31, 1",
            "1e-400, 1.5e-400, 1",
            "1e-400, 2e-400, 0",
            "1e400, 1, 1",
            "3, 1e400, 1",
            "3, -1e400, 1",
            "1e400, 2e400, 0",
            "2, 1e400, 0"
    })
    void exactDecimals(String divisor, String dividend, int expectedErrors) {
        ObjectNode schemaNode = JsonNodeFactory.instance.objectNode();
        schemaNode.set("multipleOf", DecimalNode.valueOf(new BigDecimal(divisor)));
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(schemaNode);
        assertEquals(expectedErrors, schema.validate(DecimalNode.valueOf(new BigDecimal(dividend))).size());
    }

    @Test
    void integersBeyondDoubleRange() {
        BigInteger divisor = BigInteger.TEN.pow(400).add(BigInteger.ONE);
        ObjectNode schemaNode = JsonNodeFactory.instance.objectNode();
        schemaNode.set("multipleOf", BigIntegerNode.valueOf(divisor));
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = registry.getSchema(schemaNode);
        assertEquals(1, schema.validate(BigIntegerNode.valueOf(divisor.subtract(BigInteger.ONE))).size());
        assertEquals(0, schema.validate(BigIntegerNode.valueOf(divisor)).size());
        assertEquals(0, schema.validate(BigIntegerNode.valueOf(divisor.multiply(BigInteger.valueOf(2)))).size());
        assertEquals(0, schema.validate(BigIntegerNode.valueOf(divisor.negate())).size());

        Schema even = registry.getSchema("{\"multipleOf\":2}");
        assertEquals(1, even.validate(BigIntegerNode.valueOf(divisor)).size());
        assertEquals(1, even.validate(BigIntegerNode.valueOf(divisor.negate())).size());
        assertEquals(0, even.validate(BigIntegerNode.valueOf(divisor.add(BigInteger.ONE))).size());
    }

    @ParameterizedTest
    @CsvSource({
            "2, 9007199254740993.0, 1",
            "3, 9007199254740993.0, 0",
            "9007199254740993.0, 9007199254740992.0, 1",
            "9007199254740993.0, 18014398509481986.0, 0",
            "1e-400, 1.5e-400, 1",
            "1e-400, 2e-400, 0",
            "1e400, 1, 1",
            "3, 1e400, 1",
            "3, -1e400, 1",
            "1e400, 2e400, 0"
    })
    void exactDecimalsFromReader(String divisor, String dividend, int expectedErrors) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.nodeReader(NodeReader.builder()
                        .jsonMapper(JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build())
                        .build()))
                .getSchema("{\"multipleOf\":" + divisor + "}");
        assertEquals(expectedErrors, schema.validate(dividend, InputFormat.JSON).size());
    }

    @ParameterizedTest
    @CsvSource({
            "100, 3, must be multiple of 100",
            "100.0, 3, must be multiple of 100",
            "100.00, 3, must be multiple of 100",
            "1000, 3, must be multiple of 1000",
            "2.50E+3, 3, must be multiple of 2500",
            "2.0, 3, must be multiple of 2",
            "9007199254740993, 2, must be multiple of 9007199254740993"
    })
    void exactDivisorMessage(String divisor, String dividend, String expectedMessage) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":" + divisor + "}");
        assertEquals(expectedMessage, schema.validate(dividend, InputFormat.JSON).get(0).getMessage());
    }

    @ParameterizedTest
    @CsvSource({"2.0, 2", "100.00, 100", "0.0000100, 0.00001",
            "9007199254740993.0, 9007199254740993", "1e400, 1E+400"})
    void exactDecimalDivisorMessage(String divisor, String expectedDivisor) {
        ObjectNode schemaNode = JsonNodeFactory.instance.objectNode();
        schemaNode.set("multipleOf", DecimalNode.valueOf(new BigDecimal(divisor)));
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(schemaNode);
        assertEquals("must be multiple of " + expectedDivisor,
                schema.validate(DecimalNode.valueOf(new BigDecimal("0.0000001"))).get(0).getMessage());
    }

    @ParameterizedTest
    @CsvSource({"2.0, 2", "100.00, 1E+2"})
    void defaultDivisorConversionRetainsNormalizedScale(String value, String expectedValue) {
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":2}");
        BigDecimal[] converted = { null };
        new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                DecimalNode.valueOf(new BigDecimal(value)), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDivisor(JsonNode node) {
                converted[0] = super.getDivisor(node);
                return converted[0];
            }
        };
        assertEquals(new BigDecimal(expectedValue), converted[0]);
    }

    @ParameterizedTest
    @CsvSource({"3.0, 3.0", "100.00, 100.00", "1E+2, 100", "1E-7, 0.0000001", "1E+400, 1E+400",
            "123456789012345678901234567890000, 123456789012345678901234567890000",
            "1.2345678901234567890123456789E+32, 123456789012345678901234567890000",
            "1.2345678901234567890123456789E+33, 1234567890123456789012345678900000",
            "1.2345678901234567890123456789E+34, 1.2345678901234567890123456789E+34",
            "1234567890123456789012345678901234, 1234567890123456789012345678901234"})
    void overriddenDivisorMessage(String value, String expectedDivisor) {
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":2}");
        MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                IntNode.valueOf(2), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDivisor(JsonNode node) {
                return new BigDecimal(value);
            }
        };
        ExecutionContext context = parent.createExecutionContext();
        JsonNode node = DecimalNode.valueOf(new BigDecimal("0.00000015"));
        validator.validate(context, node, node, new NodePath(PathType.JSON_POINTER));
        assertEquals(1, context.getErrors().size());
        assertEquals(expectedDivisor, context.getErrors().get(0).getArguments()[0]);
        assertEquals("must be multiple of " + expectedDivisor, context.getErrors().get(0).getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2, -100, 100, 30, Integer.MIN_VALUE, Integer.MAX_VALUE})
    void ignoresZeroDivisorFromOverride(int scale) {
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":2}");
        MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                IntNode.valueOf(2), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDivisor(JsonNode node) {
                return new BigDecimal(BigInteger.ZERO, scale);
            }
        };
        for (String value : new String[] {"1", "1.5", "0.00000015", "0"}) {
            ExecutionContext context = parent.createExecutionContext();
            JsonNode node = DecimalNode.valueOf(new BigDecimal(value));
            validator.validate(context, node, node, new NodePath(PathType.JSON_POINTER));
            assertTrue(context.getErrors().isEmpty(), "scale=" + scale + ", dividend=" + value);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "1e31, 10000000000000000000000000000000",
            "1e32, 1E+32",
            "1e-30, 0.000000000000000000000000000001",
            "1e-31, 1E-31",
            "-1e30, -1000000000000000000000000000000",
            "-1e31, -1E+31",
            "-1e-29, -0.00000000000000000000000000001",
            "-1e-30, -1E-30",
            "1e400, 1E+400",
            "1.5e31, 15000000000000000000000000000000",
            "1.5e32, 1.5E+32",
            "1.5e-29, 0.000000000000000000000000000015",
            "1.5e-30, 1.5E-30",
            "-1.5e30, -1500000000000000000000000000000",
            "-1.5e31, -1.5E+31",
            "-1.5e-28, -0.00000000000000000000000000015",
            "-1.5e-29, -1.5E-29",
            "123456789012345678901234567890000, 123456789012345678901234567890000",
            "1.2345678901234567890123456789E+33, 1234567890123456789012345678900000",
            "1.2345678901234567890123456789E+34, 1.2345678901234567890123456789E+34",
            "-123456789012345678901234567890000, -123456789012345678901234567890000",
            "-1.2345678901234567890123456789E+33, -1234567890123456789012345678900000",
            "-1.2345678901234567890123456789E+34, -1.2345678901234567890123456789E+34"})
    void divisorMessageBoundsPlainNotation(String text, String expectedDivisor) {
        BigDecimal divisor = new BigDecimal(text);
        ObjectNode schemaNode = JsonNodeFactory.instance.objectNode();
        schemaNode.set("multipleOf", DecimalNode.valueOf(divisor));
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(schemaNode);
        BigDecimal dividend = divisor.multiply(new BigDecimal("1.5"));
        List<Error> errors = schema.validate(DecimalNode.valueOf(dividend));
        assertEquals(1, errors.size());
        assertEquals("must be multiple of " + expectedDivisor, errors.get(0).getMessage());
    }

    @Test
    void inheritedDivisorUsesPlainNotation() {
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":100}");
        MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                IntNode.valueOf(100), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDivisor(JsonNode node) {
                return super.getDivisor(node);
            }
        };
        ExecutionContext context = parent.createExecutionContext();
        JsonNode node = IntNode.valueOf(1);
        validator.validate(context, node, node, new NodePath(PathType.JSON_POINTER));
        assertEquals(1, context.getErrors().size());
        assertEquals("must be multiple of 100", context.getErrors().get(0).getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1e400", "-1e400"})
    void ignoresDivisorThatOverflowsDouble(String divisor) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":" + divisor + "}");
        assertTrue(schema.validate("1", InputFormat.JSON).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void ignoresNonFiniteDivisors(double value) {
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        for (JsonNode divisor : new JsonNode[] {DoubleNode.valueOf(value), FloatNode.valueOf((float) value)}) {
            ObjectNode schemaNode = JsonNodeFactory.instance.objectNode();
            schemaNode.set("multipleOf", divisor);
            Schema schema = registry.getSchema(schemaNode);
            assertTrue(schema.validate("1", InputFormat.JSON).isEmpty());
        }
    }

    @Test
    void divisorMessageAtMinimumScale() {
        BigDecimal divisor = new BigDecimal(BigInteger.TEN, Integer.MIN_VALUE);
        ObjectNode schemaNode = JsonNodeFactory.instance.objectNode();
        schemaNode.set("multipleOf", DecimalNode.valueOf(divisor));
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(schemaNode);
        assertEquals("must be multiple of " + divisor, schema.validate(IntNode.valueOf(1)).get(0).getMessage());
    }

    @Test
    void mixedFloatingPointOperandsBeyondDoubleRange() {
        BigInteger value = BigInteger.TEN.pow(400).add(BigInteger.ONE);
        ObjectNode schemaNode = JsonNodeFactory.instance.objectNode();
        schemaNode.set("multipleOf", BigIntegerNode.valueOf(value));
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = registry.getSchema(schemaNode);
        assertEquals(1, schema.validate(DoubleNode.valueOf(1.0)).size());
        assertEquals(0, schema.validate(DoubleNode.valueOf(0.0)).size());
        Schema even = registry.getSchema("{\"multipleOf\":2.0}");
        assertEquals(1, even.validate(BigIntegerNode.valueOf(value)).size());
        assertEquals(0, even.validate(BigIntegerNode.valueOf(value.add(BigInteger.ONE))).size());
    }

    @ParameterizedTest
    @CsvSource({"2.0, 2, 0", "2.0, 3, 1", "100.00, 200, 0", "100.00, 201, 1",
            "2.0, -9223372036854775808, 0", "3.0, -9223372036854775808, 1"})
    void inheritedConversionsWithIntegralDecimalDivisor(String divisor, long dividend, int expectedErrors) {
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":2}");
        MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                DecimalNode.valueOf(new BigDecimal(divisor)), parent, parent.getSchemaContext()) { };
        ExecutionContext context = parent.createExecutionContext();
        JsonNode node = LongNode.valueOf(dividend);
        validator.validate(context, node, node, new NodePath(PathType.JSON_POINTER));
        assertEquals(expectedErrors, context.getErrors().size());
    }

    @Test
    void largeScaleDifferences() throws IOException, InterruptedException {
        runInFork("largeScaleDifferences", 30);
    }

    @Test
    void largeExponentsFromReaderAndLooseType() throws IOException, InterruptedException {
        runInFork("largeExponentsFromReaderAndLooseType", 30);
    }

    private static void runInFork(String testName, long timeoutSeconds) throws IOException, InterruptedException {
        // BigInteger arithmetic does not respond to interrupts. Isolate these extreme
        // inputs so a regression can be stopped without leaving work in the test JVM.
        Path output = Files.createTempFile("multiple-of-", ".log");
        boolean terminated = true;
        try {
            String executable = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
            String java = Paths.get(System.getProperty("java.home"), "bin", executable).toString();
            String classPath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
            List<String> command = new ArrayList<>();
            command.add(java);
            command.addAll(forkJvmArguments(ManagementFactory.getRuntimeMXBean().getInputArguments()));
            command.addAll(Arrays.asList("-Xmx128m", "-cp", classPath, MultipleOfValidatorTest.class.getName(), testName));
            Process process = new ProcessBuilder(command)
                    .redirectErrorStream(true).redirectOutput(output.toFile()).start();
            boolean finished;
            try {
                finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            } finally {
                if (process.isAlive()) {
                    terminated = false;
                    process.destroyForcibly();
                    terminated = process.waitFor(5, TimeUnit.SECONDS);
                }
            }
            assertTrue(finished, "Timed out: " + testName
                    + (terminated ? "" : "; child process is still running, output: " + output));
            int exitCode = process.exitValue();
            if (exitCode != 0) {
                assertEquals(0, exitCode, new String(Files.readAllBytes(output), StandardCharsets.UTF_8));
            }
        } finally {
            if (terminated) {
                Files.deleteIfExists(output);
            } else {
                output.toFile().deleteOnExit();
            }
        }
    }

    private static List<String> forkJvmArguments(List<String> arguments) {
        List<String> inherited = new ArrayList<>();
        for (String argument : arguments) {
            // Keep this project's coverage agent and locale, not process-specific
            // settings such as the debugger port or the parent JVM's heap sizes.
            if (argument.startsWith("-javaagent:") && argument.contains("org.jacoco.agent")
                    || argument.startsWith("-Duser.language=") || argument.startsWith("-Duser.region=")
                    || argument.startsWith("-Duser.country=") || argument.startsWith("-Duser.variant=")) {
                inherited.add(argument);
            }
        }
        return inherited;
    }

    @Test
    void forkInheritsCoverageAndLocaleWithoutProcessSpecificOptions() {
        String coverage = "-javaagent:/test/org.jacoco.agent.jar=destfile=/test/jacoco.exec";
        assertEquals(Arrays.asList(coverage, "-Duser.language=en", "-Duser.region=GB"),
                forkJvmArguments(Arrays.asList("-Xms256m", "-Xmx512m",
                        "-agentlib:jdwp=transport=dt_socket,server=y,address=127.0.0.1:5005",
                        coverage, "-Duser.language=en", "-Duser.region=GB")));
    }

    public static void main(String[] args) {
        switch (args[0]) {
            case "largeScaleDifferences":
                checkLargeScaleDifferences();
                break;
            case "largeExponentsFromReaderAndLooseType":
                checkLargeExponentsFromReaderAndLooseType();
                break;
            default:
                throw new IllegalArgumentException("Unknown test: " + args[0]);
        }
    }

    private static void checkLargeScaleDifferences() {
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        ObjectNode schemaNode = JsonNodeFactory.instance.objectNode();
        schemaNode.set("multipleOf", DecimalNode.valueOf(new BigDecimal(BigInteger.valueOf(3), Integer.MAX_VALUE)));
        Schema tinyDivisor = registry.getSchema(schemaNode);
        assertEquals(0, tinyDivisor.validate(DecimalNode.valueOf(new BigDecimal(BigInteger.valueOf(3), Integer.MIN_VALUE))).size());
        assertEquals(1, tinyDivisor.validate(DecimalNode.valueOf(new BigDecimal(BigInteger.ONE, Integer.MIN_VALUE))).size());
        assertEquals(0, tinyDivisor.validate(DecimalNode.valueOf(BigDecimal.ZERO)).size());

        schemaNode = JsonNodeFactory.instance.objectNode();
        schemaNode.set("multipleOf", DecimalNode.valueOf(new BigDecimal(BigInteger.ONE, Integer.MIN_VALUE)));
        Schema hugeDivisor = registry.getSchema(schemaNode);
        assertEquals(1, hugeDivisor.validate(DecimalNode.valueOf(new BigDecimal(BigInteger.ONE, Integer.MAX_VALUE))).size());
    }

    private static void checkLargeExponentsFromReaderAndLooseType() {
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.nodeReader(NodeReader.builder()
                        .jsonMapper(JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build())
                        .build()).schemaRegistryConfig(SchemaRegistryConfig.builder().typeLoose(true).build()));
        Schema tinyDivisor = registry.getSchema("{\"multipleOf\":1e-20000000}");
        assertEquals(0, tinyDivisor.validate("1", InputFormat.JSON).size());
        Schema thirds = registry.getSchema("{\"multipleOf\":3}");
        assertEquals(1, thirds.validate("1e5000000", InputFormat.JSON).size());
        assertEquals(1, thirds.validate("\"1e5000000\"", InputFormat.JSON).size());
        assertEquals(0, thirds.validate("\"3e5000000\"", InputFormat.JSON).size());
    }

    @Test
    void matchesDecimalRemainder() {
        Random random = new Random(1286);
        SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        for (int i = 0; i < 100; i++) {
            BigDecimal divisor = BigDecimal.valueOf(1 + random.nextInt(1000), random.nextInt(25) - 12);
            ObjectNode schemaNode = JsonNodeFactory.instance.objectNode();
            schemaNode.set("multipleOf", DecimalNode.valueOf(divisor));
            Schema schema = registry.getSchema(schemaNode);
            for (int j = 0; j < 20; j++) {
                BigDecimal dividend = BigDecimal.valueOf(random.nextInt(2001) - 1000, random.nextInt(25) - 12);
                int expectedErrors = dividend.remainder(divisor).signum() == 0 ? 0 : 1;
                assertEquals(expectedErrors, schema.validate(DecimalNode.valueOf(dividend)).size(),
                        dividend + " multipleOf " + divisor);
            }
            BigDecimal multiple = divisor.multiply(BigDecimal.valueOf(i - 50));
            assertEquals(0, schema.validate(DecimalNode.valueOf(multiple)).size());
        }
    }

    @ParameterizedTest
    @CsvSource({
            "2, 0, 0",
            "2, -9223372036854775808, 0",
            "3, -9223372036854775808, 1",
            "9223372036854775807, 9223372036854775807, 0",
            "9223372036854775807, -9223372036854775807, 0",
            "9223372036854775807, -9223372036854775808, 1",
            "1, -9223372036854775808, 0",
            "2, 2147483647, 1"
    })
    void integralFastPath(String divisor, String dividend, int expectedErrors) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":" + divisor + "}");
        assertEquals(expectedErrors, schema.validate(dividend, InputFormat.JSON).size());
    }

    @ParameterizedTest
    @CsvSource({"18, 2, 0", "18, 3, 1", "19, 2, 0", "19, 3, 1"})
    void smallAndLargePositiveScaleDifferences(int scale, int coefficient, int expectedErrors) {
        ObjectNode schemaNode = JsonNodeFactory.instance.objectNode();
        schemaNode.set("multipleOf", DecimalNode.valueOf(new BigDecimal(BigInteger.valueOf(coefficient), scale)));
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(schemaNode);
        assertEquals(expectedErrors, schema.validate(IntNode.valueOf(1)).size());
        assertEquals(expectedErrors, schema.validate(IntNode.valueOf(-1)).size());
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.5", "9007199254740993", "1e400", "9223372036854775808",
            "18446744073709551616", "-9223372036854775809", "6", "4", "9223372036854775807",
            "-9223372036854775808", "9999999999999999999", "-9999999999999999999",
            "3.0", "3.0000000000000000001", "3E+1", "3E-1"})
    void convertedDividendIsUsedBeforeIntegralFastPath(String convertedValue) {
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":3}");
        MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                IntNode.valueOf(3), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDividend(JsonNode node) {
                return new BigDecimal(convertedValue);
            }
        };
        ExecutionContext context = parent.createExecutionContext();
        JsonNode node = IntNode.valueOf(3);
        validator.validate(context, node, node, new NodePath(PathType.JSON_POINTER));
        int expectedErrors = new BigDecimal(convertedValue).remainder(BigDecimal.valueOf(3)).signum() == 0 ? 0 : 1;
        assertEquals(expectedErrors, context.getErrors().size());
    }

    @Test
    void integerNodeSubclassesKeepTheirDecimalConversion() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":3}");
        JsonNode intNode = new IntNode(6) {
            @Override
            public BigDecimal decimalValue() {
                return BigDecimal.valueOf(7);
            }
        };
        JsonNode longNode = new LongNode(6) {
            @Override
            public BigDecimal decimalValue() {
                return BigDecimal.valueOf(7);
            }
        };
        assertEquals(1, schema.validate(intNode).size());
        assertEquals(1, schema.validate(longNode).size());
    }

    @Test
    void conversionOverridesAreNotBypassed() {
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema("{\"multipleOf\":2}");
        MultipleOfValidator divisorOverride = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                IntNode.valueOf(2), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDivisor(JsonNode node) {
                return BigDecimal.valueOf(3);
            }
        };
        ExecutionContext context = parent.createExecutionContext();
        NodePath instanceLocation = new NodePath(PathType.JSON_POINTER);
        divisorOverride.validate(context, IntNode.valueOf(3), IntNode.valueOf(3), instanceLocation);
        assertTrue(context.getErrors().isEmpty());
        divisorOverride.validate(context, IntNode.valueOf(2), IntNode.valueOf(2), instanceLocation);
        assertEquals("must be multiple of 3", context.getErrors().get(0).getMessage());

        final boolean[] called = {false};
        MultipleOfValidator dividendOverride = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                IntNode.valueOf(2), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDividend(JsonNode node) {
                called[0] = true;
                return BigDecimal.valueOf(6);
            }
        };
        context = parent.createExecutionContext();
        dividendOverride.validate(context, IntNode.valueOf(3), IntNode.valueOf(3), instanceLocation);
        assertTrue(called[0]);
        assertTrue(context.getErrors().isEmpty());
    }

    @ParameterizedTest
    @CsvSource({"0, 1, 0", "0.0, 1, 0", "-0.0, 1, 0", "-2, 4, 0", "-2, 3, 1", "-0.1, 0.3, 0", "-0.1, 0.31, 1"})
    void preservesNonPositiveDivisorBehavior(String divisor, String dividend, int expectedErrors) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":" + divisor + "}");
        assertEquals(expectedErrors, schema.validate(dividend, InputFormat.JSON).size());
    }

    @ParameterizedTest
    @CsvSource({
            "2, 1e99999999999, 0",
            "2, 1e-99999999999, 1",
            "3, -1E+99999999999, 1",
            "3, +3e99999999999, 0",
            "0.03, 1e99999999999, 1",
            "0.03, -0.30e99999999999, 0",
            "7, -0.0e-99999999999, 0",
            "7, 1e999999999999999999999999, 1",
            "5, 1e999999999999999999999999, 0",
            "2, -1e-999999999999999999999999, 1"
    })
    void checksLooseExponentsBeyondBigDecimalRange(String divisor, String dividend, int expectedErrors) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.schemaRegistryConfig(SchemaRegistryConfig.builder().typeLoose(true).build()))
                .getSchema("{\"multipleOf\":" + divisor + "}");
        assertEquals(expectedErrors, schema.validate("\"" + dividend + "\"", InputFormat.JSON).size());
    }

    @ParameterizedTest
    @ValueSource(strings = { "1e99999999999", "1e-99999999999" })
    void overflowDoesNotBypassCustomDividendConversion(String text) {
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.schemaRegistryConfig(SchemaRegistryConfig.builder().typeLoose(true).build()))
                .getSchema("{\"multipleOf\":2}");
        MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                IntNode.valueOf(2), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDividend(JsonNode node) {
                return super.getDividend(node).add(BigDecimal.ONE);
            }
        };
        JsonNode input = TextNode.valueOf(text);
        assertThrows(NumberFormatException.class, () -> validator.validate(parent.createExecutionContext(),
                input, input, new NodePath(PathType.JSON_POINTER)));
    }

    @Test
    void preservesFloatConversion() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":0.1}");
        // FloatNode is still widened to double, as on the base branch.
        assertEquals(1, schema.validate(FloatNode.valueOf(0.3f)).size());
    }

    @Test
    void mixedFloatingPointConversionOverridesAreNotBypassed() {
        long value = 9007199254740993L;
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":" + value + "}");
        MultipleOfValidator divisorOverride = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                IntNode.valueOf(2), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDivisor(JsonNode node) {
                return BigDecimal.valueOf(value);
            }
        };
        ExecutionContext context = parent.createExecutionContext();
        JsonNode roundedInput = DoubleNode.valueOf((double) value);
        divisorOverride.validate(context, roundedInput, roundedInput, new NodePath(PathType.JSON_POINTER));
        assertEquals(1, context.getErrors().size());

        MultipleOfValidator dividendOverride = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                LongNode.valueOf(value), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDividend(JsonNode node) {
                return BigDecimal.valueOf(value);
            }
        };
        context = parent.createExecutionContext();
        dividendOverride.validate(context, roundedInput, roundedInput, new NodePath(PathType.JSON_POINTER));
        // The exact dividend returned by the hook equals the exact divisor.
        assertEquals(0, context.getErrors().size());

        MultipleOfValidator floatingSchemaOverride = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                DoubleNode.valueOf(2.0), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDivisor(JsonNode node) {
                return BigDecimal.valueOf(value);
            }
        };
        context = parent.createExecutionContext();
        JsonNode exactInput = LongNode.valueOf(value);
        floatingSchemaOverride.validate(context, exactInput, exactInput, new NodePath(PathType.JSON_POINTER));
        // The custom divisor is used with the exact integer returned by the dividend hook.
        assertTrue(context.getErrors().isEmpty());

        MultipleOfValidator inherited = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                LongNode.valueOf(value), parent, parent.getSchemaContext()) { };
        context = parent.createExecutionContext();
        inherited.validate(context, roundedInput, roundedInput, new NodePath(PathType.JSON_POINTER));
        assertEquals(1, context.getErrors().size());
    }

    @Test
    void exactDecimalDivisorsNeedNoScaleNormalization() {
        ObjectNode schemaNode = JsonNodeFactory.instance.objectNode();
        schemaNode.set("multipleOf", DecimalNode.valueOf(new BigDecimal(BigInteger.TEN, Integer.MIN_VALUE)));
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(schemaNode);
        assertEquals(0, schema.validate(DecimalNode.valueOf(new BigDecimal(BigInteger.valueOf(20), Integer.MIN_VALUE))).size());
        assertEquals(1, schema.validate(DecimalNode.valueOf(BigDecimal.ONE)).size());
    }

    @ParameterizedTest
    @CsvSource({
            "abs, -9007199254740993, 0, 1", "abs, -9007199254740996, 1, 1",
            "negate, 9007199254740993, 0, 1", "negate, -9007199254740993, 0, 1",
            "double, 9007199254740993, 0, 1", "double, -9007199254740993, 0, 1",
            "shift, 9007199254740993, 0, 1", "shift, -9007199254740993, 0, 1",
            "abs, 0, 0, 0"
    })
    void transformedDividendIsUsedForLongAndDoubleNodes(String operation, long value,
            int expectedIntegerErrors, int expectedFloatingPointErrors) {
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":9007199254740993}");
        int[] calls = { 0 };
        MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                LongNode.valueOf(9007199254740993L), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDividend(JsonNode node) {
                calls[0]++;
                BigDecimal dividend = super.getDividend(node);
                switch (operation) {
                    case "abs": return dividend.abs();
                    case "negate": return dividend.negate();
                    case "double": return dividend.multiply(BigDecimal.valueOf(2));
                    case "shift": return dividend.scaleByPowerOfTen(1);
                    default: throw new AssertionError(operation);
                }
            }
        };
        JsonNode[] nodes = { LongNode.valueOf(value), DoubleNode.valueOf(value) };
        int[] expectedErrors = { expectedIntegerErrors, expectedFloatingPointErrors };
        for (int i = 0; i < nodes.length; i++) {
            ExecutionContext context = parent.createExecutionContext();
            validator.validate(context, nodes[i], nodes[i], new NodePath(PathType.JSON_POINTER));
            assertEquals(expectedErrors[i], context.getErrors().size());
        }
        assertEquals(nodes.length, calls[0]);
    }

    @Test
    void usesConversionInheritedFromIntermediateSubclass() {
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":9007199254740993}");
        class AbsoluteDividendValidator extends MultipleOfValidator {
            AbsoluteDividendValidator() {
                super(SchemaLocation.of("#/multipleOf"), LongNode.valueOf(9007199254740993L),
                        parent, parent.getSchemaContext());
            }

            @Override
            protected BigDecimal getDividend(JsonNode node) {
                return super.getDividend(node).abs();
            }
        }
        MultipleOfValidator validator = new AbsoluteDividendValidator() { };
        ExecutionContext context = parent.createExecutionContext();
        JsonNode node = DoubleNode.valueOf(-9007199254740992d);
        validator.validate(context, node, node, new NodePath(PathType.JSON_POINTER));
        assertEquals(1, context.getErrors().size());
    }

    @Test
    void subclassWithoutConversionOverridesRetainsIntegerPrecision() {
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":9007199254740993}");
        MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                LongNode.valueOf(9007199254740993L), parent, parent.getSchemaContext()) { };
        ExecutionContext context = parent.createExecutionContext();
        JsonNode node = LongNode.valueOf(9007199254740992L);
        validator.validate(context, node, node, new NodePath(PathType.JSON_POINTER));
        assertEquals(1, context.getErrors().size());
    }

    @Test
    void delegatingConversionRetainsIntegerPrecision() {
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":9007199254740993}");
        MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                LongNode.valueOf(9007199254740993L), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDivisor(JsonNode node) {
                return super.getDivisor(node);
            }

            @Override
            protected BigDecimal getDividend(JsonNode node) {
                return super.getDividend(node);
            }
        };
        ExecutionContext context = parent.createExecutionContext();
        JsonNode node = LongNode.valueOf(9007199254740992L);
        validator.validate(context, node, node, new NodePath(PathType.JSON_POINTER));
        assertEquals(1, context.getErrors().size());
    }

    @Test
    void mixedInputMessageUsesTheDivisorUsedForValidation() {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":9007199254740993}");
        assertTrue(schema.validate("27021597764222979.0", InputFormat.JSON).isEmpty());
        assertEquals("must be multiple of 9007199254740993",
                schema.validate("27021597764222979.1", InputFormat.JSON).get(0).getMessage());
        assertEquals("must be multiple of 9007199254740993",
                schema.validate("2", InputFormat.JSON).get(0).getMessage());
    }

    @Test
    void divisorScaleDoesNotChangeItsExactValue() {
        long value = 9007199254740993L;
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":" + value + "}");
        MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                LongNode.valueOf(value), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDivisor(JsonNode node) {
                return super.getDivisor(node).setScale(1);
            }
        };
        ExecutionContext context = parent.createExecutionContext();
        JsonNode node = DoubleNode.valueOf((double) value);
        validator.validate(context, node, node, new NodePath(PathType.JSON_POINTER));
        assertEquals(1, context.getErrors().size());
    }

    @Test
    void constantConversionResultsDoNotDependOnInputNodeType() {
        long value = 9007199254740993L;
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":" + value + "}");
        MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                LongNode.valueOf(value), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDivisor(JsonNode node) {
                return BigDecimal.valueOf(value);
            }

            @Override
            protected BigDecimal getDividend(JsonNode node) {
                return BigDecimal.valueOf(value);
            }
        };
        for (JsonNode node : new JsonNode[] { IntNode.valueOf(2), LongNode.valueOf(value),
                DoubleNode.valueOf(value), FloatNode.valueOf(value), DecimalNode.valueOf(BigDecimal.valueOf(value)) }) {
            ExecutionContext context = parent.createExecutionContext();
            validator.validate(context, node, node, new NodePath(PathType.JSON_POINTER));
            assertTrue(context.getErrors().isEmpty(), node.getClass().getSimpleName());
        }
    }

    @Test
    void explicitRoundedConversionsAreUsedUnchanged() {
        long value = 9007199254740993L;
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":" + value + "}");
        MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                LongNode.valueOf(value), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDivisor(JsonNode node) {
                return BigDecimal.valueOf(node.doubleValue());
            }

            @Override
            protected BigDecimal getDividend(JsonNode node) {
                return BigDecimal.valueOf(node.doubleValue());
            }
        };
        for (JsonNode node : new JsonNode[] { LongNode.valueOf(value), DoubleNode.valueOf(value) }) {
            ExecutionContext context = parent.createExecutionContext();
            validator.validate(context, node, node, new NodePath(PathType.JSON_POINTER));
            assertTrue(context.getErrors().isEmpty());
        }
    }

    @ParameterizedTest
    @CsvSource({"9007199254740993, 0", "9007199254740992, 1"})
    void convertedNonFiniteInputDoesNotRoundTheDivisor(long dividend, int expectedErrors) {
        long divisor = 9007199254740993L;
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":" + divisor + "}");
        MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                LongNode.valueOf(divisor), parent, parent.getSchemaContext()) {
            @Override
            protected BigDecimal getDividend(JsonNode node) {
                return BigDecimal.valueOf(dividend);
            }
        };
        for (JsonNode node : Arrays.asList(DoubleNode.valueOf(Double.NaN), DoubleNode.valueOf(Double.POSITIVE_INFINITY),
                FloatNode.valueOf(Float.NaN), FloatNode.valueOf(Float.NEGATIVE_INFINITY))) {
            ExecutionContext context = parent.createExecutionContext();
            validator.validate(context, node, node, new NodePath(PathType.JSON_POINTER));
            assertEquals(expectedErrors, context.getErrors().size());
            if (expectedErrors != 0) {
                assertEquals("must be multiple of 9007199254740993", context.getErrors().get(0).getMessage());
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"1e400", "-1e400"})
    void ignoresDividendThatOverflowsDouble(String dividend) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":3}");
        assertTrue(schema.validate(dividend, InputFormat.JSON).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void ignoresNonFiniteDividends(double value) {
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":2}");
        for (JsonNode node : new JsonNode[] {DoubleNode.valueOf(value), FloatNode.valueOf((float) value)}) {
            assertTrue(schema.validate(node).isEmpty());
        }
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void nonFiniteDivisorOverrideIsStillUsed(double value) {
        Schema parent = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema("{\"multipleOf\":2}");
        for (JsonNode schemaNode : new JsonNode[] {DoubleNode.valueOf(value), FloatNode.valueOf((float) value)}) {
            MultipleOfValidator validator = new MultipleOfValidator(SchemaLocation.of("#/multipleOf"),
                    schemaNode, parent, parent.getSchemaContext()) {
                @Override
                protected BigDecimal getDivisor(JsonNode node) {
                    return BigDecimal.valueOf(2);
                }
            };
            ExecutionContext context = parent.createExecutionContext();
            JsonNode input = IntNode.valueOf(3);
            validator.validate(context, input, input, new NodePath(PathType.JSON_POINTER));
            assertEquals(1, context.getErrors().size());
            assertEquals("must be multiple of 2", context.getErrors().get(0).getMessage());
        }
    }

}
