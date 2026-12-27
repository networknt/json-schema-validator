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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.networknt.schema.AbsoluteIri;
import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.InvalidSchemaException;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaException;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.sun.net.httpserver.HttpServer;

/**
 * The allow and block predicates of {@link SchemaLoader} apply to redirect targets too.
 */
class SchemaLoaderRedirectTest {
    private HttpServer trusted;
    private HttpServer internal;
    private final AtomicInteger internalHits = new AtomicInteger();
    private final AtomicInteger trustedHits = new AtomicInteger();
    private String trustedPrefix;
    private String internalUrl;

    @BeforeEach
    void start() throws IOException {
        internal = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        internal.createContext("/", exchange -> {
            internalHits.incrementAndGet();
            byte[] body = "{\"const\":\"internal\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        internal.start();
        internalUrl = "http://127.0.0.1:" + internal.getAddress().getPort() + "/schema.json";

        trusted = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        trusted.createContext("/to-internal", exchange -> {
            exchange.getResponseHeaders().add("Location", internalUrl);
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        trusted.createContext("/to-fragment", exchange -> {
            exchange.getResponseHeaders().add("Location", "/schema.json#frag");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        trusted.createContext("/to-trusted", exchange -> {
            exchange.getResponseHeaders().add("Location", "/schema.json");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        });
        trusted.createContext("/schema.json", exchange -> {
            trustedHits.incrementAndGet();
            byte[] body = "{\"const\":\"trusted\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        trusted.start();
        // localhost rather than 127.0.0.1, so that the predicates can tell the two servers apart by host as well
        trustedPrefix = "http://localhost:" + trusted.getAddress().getPort() + "/";
    }

    @AfterEach
    void stop() {
        trusted.stop(0);
        internal.stop(0);
    }

    private Predicate<AbsoluteIri> trustedOnly() {
        return iri -> iri.toString().startsWith(trustedPrefix);
    }

    private static SchemaRegistry registry(SchemaLoader schemaLoader) {
        return SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.schemaLoader(schemaLoader));
    }

    /**
     * Loads a schema that references the iri, and loads the referenced schema too, which getSchema does lazily.
     */
    private static Schema refSchema(SchemaRegistry registry, String ref) {
        Schema schema = registry.getSchema("{\"$ref\":\"" + ref + "\"}");
        schema.initializeValidators();
        return schema;
    }

    private void assertRedirectRefused(SchemaRegistry registry) {
        InvalidSchemaException e = assertThrows(InvalidSchemaException.class,
                () -> refSchema(registry, trustedPrefix + "to-internal"));
        assertEquals(internalUrl, e.getError().getArguments()[0].toString());
        assertEquals(0, internalHits.get());
    }

    @Test
    void allowAppliesToRedirectTarget() {
        SchemaRegistry registry = registry(SchemaLoader.builder().fetchRemoteResources().allow(trustedOnly()).build());
        // the direct reference is refused before any request
        InvalidSchemaException direct = assertThrows(InvalidSchemaException.class,
                () -> refSchema(registry, internalUrl));
        assertEquals(internalUrl, direct.getError().getArguments()[0].toString());
        assertRedirectRefused(registry);
    }

    @Test
    void blockAppliesToRedirectTarget() {
        SchemaRegistry registry = registry(SchemaLoader.builder().fetchRemoteResources()
                .block(iri -> iri.toString().startsWith("http://127.0.0.1:")).build());
        assertRedirectRefused(registry);
    }

    @Test
    void redirectToAllowedTargetLoads() {
        SchemaRegistry registry = registry(SchemaLoader.builder().fetchRemoteResources().allow(trustedOnly()).build());
        List<Error> errors = refSchema(registry, trustedPrefix + "to-trusted").validate("\"x\"", InputFormat.JSON);
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).getMessage().contains("trusted"), errors.get(0).getMessage());
    }

    @Test
    void redirectWithoutPredicatesLoads() {
        SchemaRegistry registry = registry(SchemaLoader.builder().fetchRemoteResources().build());
        List<Error> errors = refSchema(registry, trustedPrefix + "to-internal").validate("\"x\"", InputFormat.JSON);
        assertEquals(1, errors.size());
        assertEquals(1, internalHits.get());
    }

    @Test
    void constructorAppliesPredicatesToRedirectTarget() {
        SchemaLoader schemaLoader = new SchemaLoader(Collections.emptyList(),
                Collections.singletonList(new IriResourceLoader()), trustedOnly(), null);
        assertRedirectRefused(registry(schemaLoader));
    }

    @Test
    void copyKeepsPredicates() {
        SchemaLoader schemaLoader = SchemaLoader.builder().fetchRemoteResources().allow(trustedOnly()).build();
        SchemaRegistry registry = registry(new SchemaLoader(schemaLoader));
        assertThrows(InvalidSchemaException.class, () -> refSchema(registry, internalUrl));
        assertRedirectRefused(registry);
    }

    @Test
    void copiedBuilderUsesNewPredicates() {
        SchemaLoader original = SchemaLoader.builder().fetchRemoteResources().build();
        SchemaRegistry registry = registry(SchemaLoader.builder(original).allow(trustedOnly()).build());
        assertRedirectRefused(registry);
    }

    @Test
    void ownRedirectFilterDoesNotReplacePredicates() {
        SchemaLoader schemaLoader = new SchemaLoader(Collections.emptyList(),
                Collections.singletonList(new IriResourceLoader(iri -> true)), trustedOnly(), null);
        assertRedirectRefused(registry(schemaLoader));
    }

    @Test
    void ownRedirectFilterNarrowsPredicates() {
        SchemaLoader schemaLoader = new SchemaLoader(Collections.emptyList(),
                Collections.singletonList(new IriResourceLoader(iri -> false)), trustedOnly(), null);
        SchemaRegistry registry = registry(schemaLoader);
        InvalidSchemaException e = assertThrows(InvalidSchemaException.class,
                () -> refSchema(registry, trustedPrefix + "to-trusted"));
        assertEquals(trustedPrefix + "schema.json", e.getError().getArguments()[0].toString());
        assertEquals(0, trustedHits.get());
    }

    @Test
    void loaderRemovedFromConfiguredListIsNotUsed() {
        SchemaLoader schemaLoader = SchemaLoader.builder().fetchRemoteResources().allow(trustedOnly()).build();
        schemaLoader.getResourceLoaders().clear();
        SchemaRegistry registry = registry(schemaLoader);
        assertThrows(SchemaException.class, () -> refSchema(registry, trustedPrefix + "schema.json"));
        assertEquals(0, trustedHits.get());
    }

    @Test
    void redirectTargetIsCheckedWithoutFragment() {
        Predicate<AbsoluteIri> exact = iri -> iri.toString().equals(trustedPrefix + "to-fragment")
                || iri.toString().equals(trustedPrefix + "schema.json");
        SchemaRegistry registry = registry(SchemaLoader.builder().fetchRemoteResources().allow(exact).build());
        List<Error> errors = refSchema(registry, trustedPrefix + "to-fragment").validate("\"x\"", InputFormat.JSON);
        assertEquals(1, errors.size());
        assertEquals(1, trustedHits.get());
    }
}
