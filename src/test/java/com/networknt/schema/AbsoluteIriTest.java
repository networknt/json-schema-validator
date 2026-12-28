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

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AbsoluteIriTest {

    @Test
    void absolute() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org/foo/bar.json");
        assertEquals("classpath:resource", iri.resolve("classpath:resource").toString());
    }

    @Test
    void resolveNull() {
        AbsoluteIri iri = new AbsoluteIri(null);
        assertEquals("test.json", iri.resolve("test.json").toString());
    }

    @Test
    void relativeColonDotPathSegment() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org/foo/bar.json");
        assertEquals("http://www.example.org/foo/foo:bar", iri.resolve("./foo:bar").toString());
    }

    @Test
    void relativeColonSecondSegment() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org/foo/bar.json");
        assertEquals("http://www.example.org/foo/bar/foo:bar", iri.resolve("bar/foo:bar").toString());
    }

    @Test
    void relativeColonQueryString() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org/foo/bar.json");
        assertEquals("http://www.example.org/foo/test.json?queryParam=foo:bar", iri.resolve("test.json?queryParam=foo:bar").toString());
    }

    @Test
    void relativeColonAnchor() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org/foo/bar.json");
        assertEquals("http://www.example.org/foo/test.json#foo:bar", iri.resolve("test.json#foo:bar").toString());
    }

    @ParameterizedTest
    @CsvSource({
        "main.json, child.json, child.json",
        "/main.json, child.json, /child.json",
        "dir/main.json, ../child.json, child.json",
        "https://b.com/x.json?file=/a/x, y.json, https://b.com/y.json",
        "https://b.com?v=1, y.json, https://b.com/y.json",
        "https://b.com/d/x.json, y.json?p=a/../b, https://b.com/d/y.json?p=a/../b",
        "https://b.com/d/e/main.json, ., https://b.com/d/e/",
        "https://b.com/d/e/main.json, .., https://b.com/d/",
        "https://b.com/d/x.json#/a/b, y.json#/a/../b, https://b.com/d/y.json#/a/../b",
        "https://b.com/d/x.json?v=1, ?q=a/../b, https://b.com/d/x.json?q=a/../b",
        "https://b.com/d/x.json?v=1#old, #new, https://b.com/d/x.json?v=1#new",
        "https://b.com/d/x.json, sub/.?q=a/b, https://b.com/d/sub/?q=a/b",
        "https://b.com/d/x.json, sub/.., https://b.com/d/",
        "https://b.com/d/x.json?v=1#old, '', https://b.com/d/x.json?v=1",
        "https://b.com/d/x.json, sub//child.json, https://b.com/d/sub//child.json",
        "urn:example:main, child, urn:example:child",
        "classpath:main.json, ../child.json, classpath:child.json",
        "classpath:schema/main.json, ../../common/child.json, classpath:common/child.json",
        "urn:example:main, ../child.json, urn:example:child.json",
        "resource:dir/main.json, ../../child.json, resource:child.json",
        "custom:classpath:dir/main.json, ../../child.json, custom:classpath:child.json",
        "classpath:../dir/main.json, ../../child.json, classpath:../../child.json",
        "/main.json, ../child.json, /child.json",
        "urn:example:schemas/main.json, ../child.json, urn:example:child.json",
        "custom:classpath:dir/main.json, ../child.json, custom:classpath:child.json",
        "custom:classpath:dir/a:b/main.json, ../../child.json, custom:classpath:child.json",
        "main.json, /child.json, /child.json",
        "dir/main.json, /child.json, /child.json",
        "https://b.com/a/b/../main.json, ../child.json, https://b.com/child.json",
        "https://b.com/a/b/./main.json, ../child.json, https://b.com/a/child.json",
        "https://b.com/a/../main.json, child.json, https://b.com/a/../child.json",
        "https://b.com/a/../main.json, sub/../child.json, https://b.com/a/../child.json",
        "https://b.com/a/../d/main.json, ../child.json, https://b.com/a/../child.json",
        "https://b.com/a/../main.json, ../child.json, https://b.com/child.json",
        "file:../schemas/main.json, child.json, file:../schemas/child.json",
        "file:../schemas/main.json, ../../child.json, file:../../child.json",
        "file:./../schemas/main.json, ../../child.json, file:../../child.json",
        "file:././../schemas/main.json, ../../child.json, file:../../child.json",
        "file:./../schemas/main.json, ../../../child.json, file:../../../child.json",
        "file:./../schemas/main.json, child.json, file:./../schemas/child.json",
        "classpath:./../dir/main.json, ../../child.json, classpath:../../child.json",
        "file:a/../../schemas/main.json, ../../child.json, file:../../child.json",
        "classpath:a/b/.././../../dir/main.json, ../../../child.json, classpath:../../../child.json",
        "file:a/../../../schemas/main.json, ../../child.json, file:../../../child.json",
        "file:a/../../schemas/main.json, child.json, file:a/../../schemas/child.json",
        "file:a/../schemas/main.json, ../../child.json, file:child.json",
        "file:/a/../../schemas/main.json, ../../child.json, file:/child.json",
        "file:./schemas/main.json, ../../child.json, file:child.json",
        "urn:example:./schemas/main.json, ../../child.json, urn:example:child.json",
        "../shared/main.json, child.json, ../shared/child.json",
        "main.json, ../child.json, ../child.json",
        "classpath:../common/a.json, b.json, classpath:../common/b.json",
        "jar:file:../p.jar!/s/main.json, child.json, jar:file:../p.jar!/s/child.json",
        "classpath://schema/../common/a.json, b.json, classpath://schema/../common/b.json",
        "/main.json, .//x/y.json, /.//x/y.json",
        "file:/main.json, .//x/y.json, file:/.//x/y.json",
        "https://b.com/main.json, .//x/y.json, https://b.com//x/y.json",
        "main.json, ./a:b.json, ./a:b.json",
        "dir/main.json, ../a:b.json, ./a:b.json",
        "dir/main.json, ./a:b.json, dir/a:b.json",
        "https://b.com/main.json?v=1, ?v=2, https://b.com/main.json?v=2",
        "file:///main.json, ../child.json, file:///child.json",
        "classpath:dir/main.json, ../child.json, classpath:child.json"
    })
    void resolveRelativeReference(String base, String reference, String expected) {
        assertEquals(expected, AbsoluteIri.resolve(base, reference));
    }

    @Test
    void emptyPathSegmentDoesNotIntroduceAuthority() {
        AbsoluteIri child = AbsoluteIri.of("/main.json").resolve(".//x/y.json");
        assertEquals("/z.json", child.resolve("/z.json").toString());
    }

    @Test
    void resolveChildAgainstDirectoryId() {
        AbsoluteIri base = AbsoluteIri.of("https://b.com/d/e/main.json");
        assertEquals("https://b.com/d/e/child.json", base.resolve(".").resolve("child.json").toString());
        assertEquals("https://b.com/d/child.json", base.resolve("..").resolve("child.json").toString());
    }

    @Test
    void relativeAtDocument() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org/foo/bar.json");
        assertEquals("http://www.example.org/foo/test.json", iri.resolve("test.json").toString());
    }

    @Test
    void relativeAtDirectory() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org/foo/");
        assertEquals("http://www.example.org/foo/test.json", iri.resolve("test.json").toString());
    }

    @Test
    void relativeAtRoot() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org");
        assertEquals("http://www.example.org/test.json", iri.resolve("test.json").toString());
    }

    @Test
    void relativeAtRootWithTrailingSlash() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org/");
        assertEquals("http://www.example.org/test.json", iri.resolve("test.json").toString());
    }

    @Test
    void relativeAtRootWithSchemeSpecificPart() {
        AbsoluteIri iri = new AbsoluteIri("classpath:resource");
        assertEquals("classpath:test.json", iri.resolve("test.json").toString());
    }

    @Test
    void relativeAtRootWithSchemeSpecificPartNoPath() {
        AbsoluteIri iri = new AbsoluteIri("classpath:");
        assertEquals("classpath:test.json", iri.resolve("test.json").toString());
    }

    @Test
    void relativeAtRootWithSchemeSpecificPartSlash() {
        AbsoluteIri iri = new AbsoluteIri("classpath:/resource");
        assertEquals("classpath:/test.json", iri.resolve("test.json").toString());
    }

    @Test
    void relativeAtRootWithSchemeSpecificPartNoPathTrailingSlash() {
        AbsoluteIri iri = new AbsoluteIri("classpath:/");
        assertEquals("classpath:/test.json", iri.resolve("test.json").toString());
    }

    @Test
    void relativeAtRootWithSchemeSpecificPartTrailingSlash() {
        AbsoluteIri iri = new AbsoluteIri("classpath:resource/");
        assertEquals("classpath:resource/test.json", iri.resolve("test.json").toString());
    }

    @Test
    void relativeParentWithSchemeSpecificPart() {
        AbsoluteIri iri = new AbsoluteIri("classpath:resource/hello/world/testing.json");
        assertEquals("classpath:resource/test.json", iri.resolve("../../test.json").toString());
    }

    @Test
    void rootColonDotPathSegment() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org/foo/bar.json");
        assertEquals("http://www.example.org/foo:bar", iri.resolve("/foo:bar").toString());
    }

    @Test
    void rootColonSecondSegment() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org/foo/bar.json");
        assertEquals("http://www.example.org/bar/foo:bar", iri.resolve("/bar/foo:bar").toString());
    }

    @Test
    void rootAbsoluteAtDocument() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org/foo/bar.json");
        assertEquals("http://www.example.org/test.json", iri.resolve("/test.json").toString());
    }

    @Test
    void rootAbsoluteAtDirectory() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org/foo/");
        assertEquals("http://www.example.org/test.json", iri.resolve("/test.json").toString());
    }

    @Test
    void rootAbsoluteAtRoot() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org");
        assertEquals("http://www.example.org/test.json", iri.resolve("/test.json").toString());
    }

    @Test
    void rootAbsoluteAtRootWithTrailingSlash() {
        AbsoluteIri iri = new AbsoluteIri("http://www.example.org/");
        assertEquals("http://www.example.org/test.json", iri.resolve("/test.json").toString());
    }

    @Test
    void rootAbsoluteAtRootSchemeSpecificPart() {
        AbsoluteIri iri = new AbsoluteIri("classpath:resource");
        assertEquals("classpath:resource/test.json", iri.resolve("/test.json").toString());
    }

    @Test
    void networkPath() {
        AbsoluteIri iri = new AbsoluteIri("https://www.example.org/foo/bar.json");
        assertEquals("https://www.example.com/test.json", iri.resolve("//www.example.com/test.json").toString());
        assertEquals("https://b.com", iri.resolve("//b.com").toString());
    }

    @Test
    void preserveDotSegmentsForSchemaLookup() {
        AbsoluteIri iri = AbsoluteIri.of("https://a.com/x.json");
        assertEquals("https://b.com/a/../c.json", iri.resolve("//b.com/a/../c.json").toString());
        assertEquals("https://a.com/a/./c.json", iri.resolve("/a/./c.json").toString());
        assertEquals("https://a.com/a/../c.json", iri.resolve("https://a.com/a/../c.json").toString());
        assertEquals("classpath://schema/../common/a.json", iri.resolve("classpath://schema/../common/a.json").toString());
    }

    @Test
    void relativePathWithEmptyAuthority() {
        assertEquals("///child.json", AbsoluteIri.resolve("///main.json", "child.json"));
        assertEquals("file:///child.json", AbsoluteIri.resolve("file:///main.json", "child.json"));
        assertEquals("///child.json", AbsoluteIri.resolve("///main.json", "../../child.json"));
    }

    @Test
    void networkPathRelativeBaseWithColon() {
        AbsoluteIri iri = new AbsoluteIri("dir/a:b.json");
        assertEquals("//b.com/x.json", iri.resolve("//b.com/x.json").toString());
    }

    @Test
    void networkPathClasspathBase() {
        AbsoluteIri iri = new AbsoluteIri("classpath:schema/main.json");
        assertEquals("classpath://other/x.json", iri.resolve("//other/x.json").toString());
    }

    @Test
    void networkPathUrnBase() {
        AbsoluteIri iri = new AbsoluteIri("urn:example:main");
        assertEquals("urn://other/x.json", iri.resolve("//other/x.json").toString());
    }

    @Test
    void networkPathSchemelessBase() {
        AbsoluteIri iri = new AbsoluteIri("schema/main.json");
        assertEquals("//other/x.json", iri.resolve("//other/x.json").toString());
    }

    @Test
    void networkPathSchemelessBaseKeepsAuthority() {
        AbsoluteIri iri = AbsoluteIri.of("schema/main.json").resolve("//other/x.json");
        assertEquals("//other/x.json", iri.toString());
        assertEquals("//other/y.json", iri.resolve("/y.json").toString());
        assertEquals("//other/y.json", iri.resolve("../../y.json").toString());
        assertEquals("//other/y.json", iri.resolve("y.json").toString());
        assertEquals("//other", AbsoluteIri.of("//other").getSchemeAuthority());
    }

    @Test
    void absoluteOpaqueKeepsDotSegments() {
        AbsoluteIri iri = new AbsoluteIri("https://a.com/x.json");
        assertEquals("classpath:a/../c.json", iri.resolve("classpath:a/../c.json").toString());
        assertEquals("urn:example:a/../c", iri.resolve("urn:example:a/../c").toString());
    }

    @Test
    void networkPathAuthorityEndsAtQueryOrFragment() {
        AbsoluteIri iri = new AbsoluteIri("https://a.com/x.json");
        assertEquals("https://b.com?file=/a/../c.json", iri.resolve("//b.com?file=/a/../c.json").toString());
        assertEquals("https://b.com#/a/../x", iri.resolve("//b.com#/a/../x").toString());
    }

    @Test
    void rootPathAuthorityEndsAtQuery() {
        AbsoluteIri iri = new AbsoluteIri("https://b.com?file=/a/../c.json");
        assertEquals("https://b.com/y.json", iri.resolve("/y.json").toString());
    }

    @Test
    void schemeStopsAtPathQueryOrFragment() {
        assertEquals("", AbsoluteIri.of("dir/a:b.json").getScheme());
        assertEquals("", AbsoluteIri.of("dir?q=a:b").getScheme());
        assertEquals("", AbsoluteIri.of("dir#a:b").getScheme());
        assertEquals("", AbsoluteIri.of(":abc").getScheme());
        assertEquals("svn+ssh", AbsoluteIri.of("svn+ssh://host/repo").getScheme());
    }

    @Test
    void wrappedSchemeKeepsAuthority() {
        AbsoluteIri iri = AbsoluteIri.of("custom:https://host/a/main.json");
        assertEquals("custom:https://host/b.json", iri.resolve("/b.json").toString());
        assertEquals("custom:https://host/b.json", iri.resolve("../../b.json").toString());
        assertEquals("custom://other/b.json", iri.resolve("//other/b.json").toString());
    }

    @Test
    void customScheme() {
        AbsoluteIri iri = AbsoluteIri.of("my_app://host/x.json");
        assertEquals("my_app", iri.getScheme());
        assertEquals("my_app://other/y.json", iri.resolve("//other/y.json").toString());
    }

    @Test
    void schemeClasspath() {
        assertEquals("classpath", AbsoluteIri.of("classpath:resource/test.json").getScheme());
    }

    @Test
    void schemeHttps() {
        assertEquals("https", AbsoluteIri.of("https://www.example.org").getScheme());
    }

    @Test
    void schemeNone() {
        assertEquals("", AbsoluteIri.of("relative").getScheme());
    }

    @Test
    void schemeUrn() {
        assertEquals("urn", AbsoluteIri.of("urn:isbn:1234567890").getScheme());
    }

}
