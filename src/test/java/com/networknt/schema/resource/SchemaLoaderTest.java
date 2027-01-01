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
package com.networknt.schema.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.networknt.schema.AbsoluteIri;
import com.networknt.schema.InvalidSchemaException;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

public class SchemaLoaderTest {
    @Test
    void allow() {
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.schemaLoader(
                        schemaLoader -> schemaLoader.allow(iri -> iri.toString().startsWith("classpath:"))));
        InvalidSchemaException invalidSchemaException = assertThrows(InvalidSchemaException.class,
                () -> factory.getSchema(SchemaLocation.of("http://www.example.org/schema")));
        assertEquals("http://www.example.org/schema", invalidSchemaException.getError().getArguments()[0].toString());
        Schema schema = factory.getSchema(SchemaLocation.of("classpath:schema/example-main.json"));
        assertNotNull(schema);
    }

    @Test
    void block() {
        SchemaRegistry factory = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12,
                builder -> builder.schemaLoader(schemaLoader -> schemaLoader.block(iri -> true)));
        InvalidSchemaException invalidSchemaException = assertThrows(InvalidSchemaException.class,
                () -> factory.getSchema(SchemaLocation.of("classpath:schema/example-main.json")));
        assertEquals("classpath:schema/example-main.json",
                invalidSchemaException.getError().getArguments()[0].toString());
    }


    @Test
    void enablingRemoteFetchingDoesNotChangePreviouslyBuiltLoader() {
        SchemaLoader.Builder builder = SchemaLoader.builder();
        SchemaLoader offline = builder.build();
        SchemaLoader online = builder.fetchRemoteResources().build();
        AbsoluteIri iri = AbsoluteIri.of("https://example.invalid/schema");

        assertEquals(Collections.emptyList(), offline.getResourceLoaders());
        assertNull(offline.getSchemaResource(iri));
        assertEquals(Arrays.asList(IriResourceLoader.HTTP_ONLY), online.getResourceLoaders());
        // getSchemaResource only returns the input stream source; no network request is made.
        assertNotNull(online.getSchemaResource(iri));
    }

    @Test
    void repeatedBuildsDoNotAccumulateRemoteLoaders() {
        SchemaLoader.Builder builder = SchemaLoader.builder().fetchRemoteResources();
        SchemaLoader first = builder.build();
        SchemaLoader second = builder.build();
        SchemaLoader offline = builder.fetchRemoteResources(false).build();

        assertEquals(Arrays.asList(IriResourceLoader.HTTP_ONLY), first.getResourceLoaders());
        assertEquals(Arrays.asList(IriResourceLoader.HTTP_ONLY), second.getResourceLoaders());
        assertEquals(Collections.emptyList(), offline.getResourceLoaders());
        assertNull(offline.getSchemaResource(AbsoluteIri.of("https://example.invalid/schema")));
    }

    @Test
    void builderChangesDoNotAffectPreviouslyBuiltLoaderLists() {
        ResourceLoader firstResource = iri -> null;
        ResourceLoader secondResource = iri -> null;
        SchemaIdResolver firstResolver = iri -> null;
        SchemaIdResolver secondResolver = iri -> null;
        SchemaLoader.Builder builder = SchemaLoader.builder()
                .resourceLoaders(loaders -> loaders.add(firstResource))
                .schemaIdResolvers(resolvers -> resolvers.add(firstResolver));
        SchemaLoader first = builder.build();
        SchemaLoader second = builder.resourceLoaders(loaders -> loaders.add(secondResource))
                .schemaIdResolvers(resolvers -> resolvers.add(secondResolver)).build();

        assertEquals(Arrays.asList(firstResource), first.getResourceLoaders());
        assertEquals(Arrays.asList(firstResolver), first.getSchemaIdResolvers());
        assertEquals(Arrays.asList(firstResource, secondResource), second.getResourceLoaders());
        assertEquals(Arrays.asList(firstResolver, secondResolver), second.getSchemaIdResolvers());
    }

    @Test
    void changingBuiltLoaderListsDoesNotAffectBuilderOrAnotherLoader() {
        ResourceLoader resource = iri -> null;
        SchemaIdResolver resolver = iri -> null;
        SchemaLoader.Builder builder = SchemaLoader.builder().resourceLoaders(loaders -> loaders.add(resource))
                .schemaIdResolvers(resolvers -> resolvers.add(resolver));
        SchemaLoader first = builder.build();
        SchemaLoader second = builder.build();
        first.getResourceLoaders().clear();
        first.getSchemaIdResolvers().clear();

        assertEquals(Arrays.asList(resource), second.getResourceLoaders());
        assertEquals(Arrays.asList(resolver), second.getSchemaIdResolvers());
        SchemaLoader third = builder.build();
        assertEquals(Arrays.asList(resource), third.getResourceLoaders());
        assertEquals(Arrays.asList(resolver), third.getSchemaIdResolvers());
    }

    @Test
    void remoteFallbackOnlyHandlesHttpAndHttps() {
        SchemaLoader loader = SchemaLoader.getRemoteFetcher();
        assertNotNull(loader.getSchemaResource(AbsoluteIri.of("HTTP://example.invalid/schema")));
        assertNotNull(loader.getSchemaResource(AbsoluteIri.of("https://example.invalid/schema")));
        assertNull(loader.getSchemaResource(AbsoluteIri.of("file:///schema.json")));
        assertNull(loader.getSchemaResource(AbsoluteIri.of("ftp://example.invalid/schema")));
        assertNull(loader.getSchemaResource(AbsoluteIri.of("urn:example:schema")));
    }

    @Test
    void remoteFallbackChecksMappedSchemeWithRedirectPolicy() {
        SchemaLoader loader = SchemaLoader.builder(SchemaLoader.getRemoteFetcher())
                .allow(iri -> true)
                .schemaIdResolvers(ids -> ids.mapPrefix("https://example.invalid/", "file:///"))
                .build();
        assertNull(loader.getSchemaResource(AbsoluteIri.of("https://example.invalid/schema.json")));
    }

    @Test
    void explicitLoaderCanHandleLocalResources(@TempDir Path directory) throws IOException {
        Path schemaFile = Files.write(directory.resolve("schema.json"), "{}".getBytes(StandardCharsets.UTF_8));
        AbsoluteIri local = AbsoluteIri.of(schemaFile.toUri().toString());
        SchemaLoader loader = SchemaLoader.builder().fetchRemoteResources()
                .resourceLoaders(loaders -> loaders.add(IriResourceLoader.getInstance())).build();
        try (InputStream stream = loader.getSchemaResource(local).getInputStream()) {
            assertEquals('{', stream.read());
            assertEquals('}', stream.read());
            assertEquals(-1, stream.read());
        }
    }

    @Test
    void remoteFallbackRemainsLastWhenBuilderAddsResourceLoaders() {
        ResourceLoader firstResource = iri -> null;
        ResourceLoader secondResource = iri -> null;
        SchemaLoader.Builder builder = SchemaLoader.builder()
                .resourceLoaders(loaders -> loaders.add(firstResource)).fetchRemoteResources();
        SchemaLoader first = builder.build();
        SchemaLoader second = builder.resourceLoaders(loaders -> loaders.add(secondResource)).build();

        assertEquals(Arrays.asList(firstResource, IriResourceLoader.HTTP_ONLY), first.getResourceLoaders());
        assertEquals(Arrays.asList(firstResource, secondResource, IriResourceLoader.HTTP_ONLY),
                second.getResourceLoaders());
    }

    @Test
    void disablingAutomaticFetchingPreservesExplicitResourceLoader() {
        IriResourceLoader explicit = new IriResourceLoader();
        SchemaLoader.Builder builder = SchemaLoader.builder().resourceLoaders(loaders -> loaders.add(explicit));
        SchemaLoader enabled = builder.fetchRemoteResources().build();
        SchemaLoader disabled = builder.fetchRemoteResources(false).build();

        assertEquals(Arrays.asList(explicit, IriResourceLoader.HTTP_ONLY), enabled.getResourceLoaders());
        assertEquals(Arrays.asList(explicit), disabled.getResourceLoaders());
    }
}
