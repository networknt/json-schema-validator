/*
 * Copyright (c) 2023 the original author or authors.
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

import org.junit.jupiter.api.Test;

import tools.jackson.core.JacksonException;
import com.networknt.schema.output.OutputUnit;
import com.networknt.schema.serialization.JsonMapperFactory;

/**
 * ContentSchemaValidatorTest.
 */
class ContentSchemaValidatorTest {
    @Test
    void annotationCollection() throws JacksonException {
        String schemaData = "{\r\n"
                + "    \"type\": \"string\",\r\n"
                + "    \"contentMediaType\": \"application/jwt\",\r\n"
                + "    \"contentSchema\": {\r\n"
                + "        \"type\": \"array\",\r\n"
                + "        \"minItems\": 2,\r\n"
                + "        \"prefixItems\": [\r\n"
                + "            {\r\n"
                + "                \"const\": {\r\n"
                + "                    \"typ\": \"JWT\",\r\n"
                + "                    \"alg\": \"HS256\"\r\n"
                + "                }\r\n"
                + "            },\r\n"
                + "            {\r\n"
                + "                \"type\": \"object\",\r\n"
                + "                \"required\": [\"iss\", \"exp\"],\r\n"
                + "                \"properties\": {\r\n"
                + "                    \"iss\": {\"type\": \"string\"},\r\n"
                + "                    \"exp\": {\"type\": \"integer\"}\r\n"
                + "                }\r\n"
                + "            }\r\n"
                + "        ]\r\n"
                + "    }\r\n"
                + "}";
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        Schema schema = factory.getSchema(schemaData);

        String inputData = "\"helloworld\"";

        OutputUnit outputUnit = schema.validate(inputData, InputFormat.JSON, OutputFormat.LIST, executionConfiguration -> {
            executionConfiguration.executionConfig(executionConfig -> executionConfig
					.annotationCollectionEnabled(true).annotationCollectionFilter(keyword -> true));
        });
        String output = JsonMapperFactory.getInstance().writeValueAsString(outputUnit);
        String expected = "{\"valid\":true,\"details\":[{\"valid\":true,\"evaluationPath\":\"\",\"schemaLocation\":\"#\",\"instanceLocation\":\"\",\"annotations\":{\"contentMediaType\":\"application/jwt\",\"contentSchema\":{\"type\":\"array\",\"minItems\":2,\"prefixItems\":[{\"const\":{\"typ\":\"JWT\",\"alg\":\"HS256\"}},{\"type\":\"object\",\"required\":[\"iss\",\"exp\"],\"properties\":{\"iss\":{\"type\":\"string\"},\"exp\":{\"type\":\"integer\"}}}]}}}]}";
        assertEquals(expected, output);
    }

    @Test
    void emptyStringIsNotJson() {
        String schemaData = "{\"contentMediaType\": \"application/json\"}";
        Schema schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7).getSchema(schemaData);

        assertEquals(1, schema.validate("\"\"", InputFormat.JSON).size());
        assertEquals(1, schema.validate("\"  \"", InputFormat.JSON).size());
        assertEquals(0, schema.validate("\"{}\"", InputFormat.JSON).size());
        assertEquals(0, schema.validate("\"null\"", InputFormat.JSON).size());
    }
}
