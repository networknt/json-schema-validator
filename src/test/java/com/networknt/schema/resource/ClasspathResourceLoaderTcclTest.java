/*
 * Copyright (c) 2026 the original author or authors.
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
package com.networknt.schema.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.networknt.schema.AbsoluteIri;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.dialect.DialectId;
import com.networknt.schema.dialect.Dialects;

/**
 * Tests that the default {@link ClasspathResourceLoader} falls back to this library's own class
 * loader when the thread-context class loader (as in OSGi) cannot see the bundled resources.
 */
class ClasspathResourceLoaderTcclTest {

    private static final String META_SCHEMA_RESOURCE = "draft/2020-12/schema";

    /** A class loader that, like an OSGi TCCL, cannot see this library's resources. */
    private static ClassLoader blindClassLoader() {
        return new ClassLoader(null) {
            @Override
            public InputStream getResourceAsStream(String name) {
                return null;
            }
        };
    }

    private static <T> T withContextClassLoader(ClassLoader cl, Callable<T> body) throws Exception {
        Thread current = Thread.currentThread();
        ClassLoader previous = current.getContextClassLoader();
        current.setContextClassLoader(cl);
        try {
            return body.call();
        } finally {
            current.setContextClassLoader(previous);
        }
    }

    @Test
    void metaSchemaLoadsWhenContextClassLoaderCannotSeeResources() throws Exception {
        Schema metaSchema = withContextClassLoader(blindClassLoader(),
                () -> SchemaRegistry.withDefaultDialect(Dialects.getDraft202012())
                        .getSchema(SchemaLocation.of(DialectId.DRAFT_2020_12)));
        assertNotNull(metaSchema);
    }

    @Test
    void contextClassLoaderStillWinsWhenItCanSeeTheResource() throws Exception {
        byte[] sentinel = "SENTINEL".getBytes(StandardCharsets.UTF_8);
        ClassLoader sentinelLoader = new ClassLoader(null) {
            @Override
            public InputStream getResourceAsStream(String name) {
                return META_SCHEMA_RESOURCE.equals(name) ? new ByteArrayInputStream(sentinel) : null;
            }
        };
        byte[] read = withContextClassLoader(sentinelLoader, () -> {
            InputStreamSource source = ClasspathResourceLoader.getInstance()
                    .getResource(AbsoluteIri.of("classpath:" + META_SCHEMA_RESOURCE));
            try (InputStream in = source.getInputStream()) {
                byte[] buffer = new byte[sentinel.length];
                assertEquals(sentinel.length, in.read(buffer));
                return buffer;
            }
        });
        assertEquals("SENTINEL", new String(read, StandardCharsets.UTF_8));
    }

    @Test
    void explicitCustomClassLoaderSourceIsNotOverridden() {
        ClasspathResourceLoader loader = new ClasspathResourceLoader(
                ClasspathResourceLoaderTcclTest::blindClassLoader);
        InputStreamSource source = loader.getResource(AbsoluteIri.of("classpath:" + META_SCHEMA_RESOURCE));
        assertNotNull(source);
        assertThrows(FileNotFoundException.class, source::getInputStream);
    }

    private static ClassLoader classLoaderWithResource(String resourceName) {
        return new ClassLoader(null) {
            @Override
            public InputStream getResourceAsStream(String name) {
                return resourceName.equals(name) ? new ByteArrayInputStream(new byte[] { 42 }) : null;
            }
        };
    }

    @ParameterizedTest
    @ValueSource(strings = { ".schema.json", "./schema.json", "schemas/./schema.json", "schemas/../schema.json" })
    void preservesExactFileNamesContainingDots(String name) throws Exception {
        ClasspathResourceLoader loader = new ClasspathResourceLoader(() -> classLoaderWithResource(name));
        try (InputStream in = loader.getResource(AbsoluteIri.of("classpath:" + name)).getInputStream()) {
            assertEquals(42, in.read());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "classpath:/schema.json", "resource:/schema.json" })
    void exactResourceNameWinsBeforeLeadingSlashFallback(String iri) throws Exception {
        ClassLoader bothNames = new ClassLoader(null) {
            @Override
            public InputStream getResourceAsStream(String name) {
                if ("/schema.json".equals(name)) {
                    return new ByteArrayInputStream(new byte[] { 42 });
                }
                return "schema.json".equals(name) ? new ByteArrayInputStream(new byte[] { 7 }) : null;
            }
        };
        withContextClassLoader(bothNames, () -> {
            InputStreamSource source = ClasspathResourceLoader.getInstance().getResource(AbsoluteIri.of(iri));
            try (InputStream in = source.getInputStream()) {
                assertEquals(42, in.read());
            }
            return null;
        });
    }

    @ParameterizedTest
    @ValueSource(strings = { "classpath:", "classpath:/", "classpath://", "classpath:///",
            "resource:", "resource:/", "resource://", "resource:///" })
    void explicitClassLoaderResolvesOnlyRequestedResource(String prefix) throws Exception {
        ClasspathResourceLoader loader = new ClasspathResourceLoader(() -> classLoaderWithResource("schema.json"));
        try (InputStream in = loader.getResource(AbsoluteIri.of(prefix + "schema.json")).getInputStream()) {
            assertEquals(42, in.read());
        }
        InputStreamSource missing = loader.getResource(AbsoluteIri.of(prefix + "xschema.json"));
        assertThrows(FileNotFoundException.class, missing::getInputStream);
    }

    @ParameterizedTest
    @ValueSource(strings = { "classpath:", "classpath:/", "classpath://", "classpath:///",
            "resource:", "resource:/", "resource://", "resource:///" })
    void ownClassLoaderFallbackResolvesOnlyRequestedResource(String prefix) throws Exception {
        withContextClassLoader(blindClassLoader(), () -> {
            ClasspathResourceLoader loader = ClasspathResourceLoader.getInstance();
            try (InputStream in = loader.getResource(AbsoluteIri.of(prefix + META_SCHEMA_RESOURCE)).getInputStream()) {
                assertNotNull(in);
            }
            InputStreamSource missing = loader.getResource(AbsoluteIri.of(prefix + "x" + META_SCHEMA_RESOURCE));
            assertThrows(FileNotFoundException.class, missing::getInputStream);
            return null;
        });
    }

    @ParameterizedTest
    @ValueSource(strings = { "classpath:", "classpath:/", "classpath://", "classpath:///",
            "classpath:////", "classpath://///", "classpath:////////",
            "resource:", "resource:/", "resource://", "resource:///",
            "resource:////", "resource://///", "resource:////////",
            "classpath:.", "classpath:./", "classpath:/./", "classpath:/.//", "classpath:.//.",
            "resource:.", "resource:./", "resource:/./", "resource:/.//", "resource:.//.",
            "classpath:..", "resource:..", "classpath:schemas/", "resource:schemas/",
            "classpath:schemas/.", "resource:schemas/.." })
    void emptyOrDirectoryPathFailsBeforeClassLoaderLookup(String iri) throws Exception {
        List<String> lookups = new ArrayList<>();
        ClassLoader recording = new ClassLoader(null) {
            @Override
            public InputStream getResourceAsStream(String name) {
                lookups.add(name);
                return new ByteArrayInputStream(new byte[] { 42 });
            }
        };
        AbsoluteIri absoluteIri = AbsoluteIri.of(iri);
        ClasspathResourceLoader loader = new ClasspathResourceLoader(() -> recording);
        assertThrows(FileNotFoundException.class, loader.getResource(absoluteIri)::getInputStream);
        assertTrue(lookups.isEmpty(), lookups::toString);

        withContextClassLoader(recording, () -> {
            assertThrows(FileNotFoundException.class,
                    ClasspathResourceLoader.getInstance().getResource(absoluteIri)::getInputStream);
            assertTrue(lookups.isEmpty(), lookups::toString);
            return null;
        });
    }
}
