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

import java.util.Objects;

import com.networknt.schema.utils.Strings;

/**
 * The absolute IRI is an IRI without the fragment.
 * <p>
 * absolute-IRI = scheme ":" ihier-part [ "?" iquery ]
 * <p>
 * This does not attempt to validate whether the value really conforms to an
 * absolute IRI format as in earlier drafts the IDs are not defined as such.
 */
public class AbsoluteIri {
    private final String value;

    /**
     * Constructs a new IRI given the value.
     * 
     * @param value String
     */
    public AbsoluteIri(String value) {
        this.value = value;
    }

    /**
     * Constructs a new IRI given the value.
     * 
     * @param iri the value
     * @return the new absolute IRI
     */
    public static AbsoluteIri of(String iri) {
        return new AbsoluteIri(iri);
    }

    /**
     * Constructs a new IRI by parsing the given string and then resolving it
     * against this IRI.
     * 
     * @param iri to resolve
     * @return the new absolute IRI
     */
    public AbsoluteIri resolve(String iri) {
        return new AbsoluteIri(resolve(this.value, iri));
    }

    /**
     * Gets the scheme of the IRI.
     * 
     * @return the scheme
     */
    public String getScheme() {
        return getScheme(this.value);
    }

    /**
     * Returns the scheme and authority components of the IRI.
     * 
     * @return the scheme and authority components
     */
    protected String getSchemeAuthority() {
        return getSchemeAuthority(this.value);
    }

    // Custom loaders may use non-standard schemes. Only a colon in the first
    // segment, before any query or fragment, separates a scheme from the rest.
    private static int schemeEnd(String iri) {
        for (int x = 0; x < iri.length(); x++) {
            char ch = iri.charAt(x);
            if (ch == ':') {
                return x;
            } else if (ch == '/' || ch == '?' || ch == '#') {
                break;
            }
        }
        return -1;
    }

    /**
     * Constructs a new IRI by parsing the given string and then resolving it
     * against this IRI.
     *
     * @param parent the parent absolute IRI
     * @param iri    to resolve
     * @return the new absolute IRI
     */
    public static String resolve(String parent, String iri) {
        if (parent == null || schemeEnd(iri) >= 0) {
            return iri;
        }
        if (iri.startsWith("//")) {
            String scheme = getScheme(parent);
            return scheme.isEmpty() ? iri : scheme + ":" + iri;
        }
        if (iri.startsWith("/")) {
            return getSchemeAuthority(parent) + iri;
        }

        // An empty path inherits the base path and, unless replaced, its query.
        if (iri.isEmpty() || iri.startsWith("#")) {
            int fragment = parent.indexOf('#');
            return (fragment < 0 ? parent : parent.substring(0, fragment)) + iri;
        }
        String base = parent.substring(0, pathEnd(parent));
        if (iri.startsWith("?")) {
            return base + iri;
        }
        int end = pathEnd(iri);
        return resolveRelativePath(base, iri.substring(0, end)) + iri.substring(end);
    }

    private static int pathEnd(String iri) {
        for (int i = 0; i < iri.length(); i++) {
            char ch = iri.charAt(i);
            if (ch == '?' || ch == '#') {
                return i;
            }
        }
        return iri.length();
    }

    private static String resolveRelativePath(String base, String path) {
        int authority = getAuthorityStart(base);
        int start;
        if (authority >= 0) {
            start = firstDelimiter(base, authority);
            if (start == base.length()) {
                base += "/";
            }
        } else {
            // Protect opaque namespaces and wrapped schemes (urn:example:, custom:classpath:).
            // A colon after the first slash belongs to the path.
            start = base.lastIndexOf(':', firstDelimiter(base, 0)) + 1;
        }

        // Cancel segments in the reference first. A sibling lookup must retain
        // the literal base directory, including any dot segments in its resource key.
        StringBuilder tail = new StringBuilder();
        int parents = 0;
        String[] segments = Strings.split(path, '/');
        for (int i = 0; i < segments.length; i++) {
            String segment = segments[i];
            if ("..".equals(segment)) {
                if (tail.length() == 0) {
                    parents++;
                } else {
                    tail.setLength(tail.lastIndexOf("/", tail.length() - 2) + 1);
                }
            } else if (!".".equals(segment)) {
                tail.append(segment);
                if (i < segments.length - 1) {
                    tail.append('/');
                }
            }
        }

        boolean rooted = base.startsWith("/", start);
        int root = rooted ? start + 1 : start;
        StringBuilder result = resolveDirectory(base, root, rooted, parents);
        result.append(tail);

        // Do not let an empty segment introduce an authority or a colon introduce a scheme.
        if (authority < 0 && result.indexOf("//", start) == start) {
            result.insert(start, "/.");
        }
        String resolved = result.toString();
        return root == 0 && schemeEnd(resolved) >= 0 ? "./" + resolved : resolved;
    }

    private static StringBuilder resolveDirectory(String base, int root, boolean rooted, int parents) {
        int end = Math.max(root, base.lastIndexOf('/') + 1);
        // Only interpret a base segment when a parent step reaches it. Crossing
        // an existing ".." requires one more step, while "." consumes none.
        while (parents > 0 && end > root) {
            int previous = Math.max(root, base.lastIndexOf('/', end - 2) + 1);
            String segment = base.substring(previous, end - 1);
            if ("..".equals(segment)) {
                parents++;
            } else if (!".".equals(segment)) {
                parents--;
            }
            end = previous;
        }
        StringBuilder directory = new StringBuilder(base.substring(0, end));
        // Scheme prefixes act as roots unless the base path already starts with "../".
        // Leading "./" segments do not change whether the path is parent-relative.
        int relativeStart = root;
        while (base.startsWith("./", relativeStart)) {
            relativeStart += 2;
        }
        if (!rooted && (root == 0 || base.startsWith("../", relativeStart))) {
            for (int i = 0; i < parents; i++) {
                directory.append("../");
            }
        }
        return directory;
    }

    /**
     * Returns the index of the authority, after "://" or a leading "//".
     *
     * @param iri to parse
     * @return the index of the authority, or -1 if there is no authority
     */
    private static int getAuthorityStart(String iri) {
        if (iri.startsWith("//")) {
            return 2;
        }
        // A loader may wrap another scheme, as in custom:https://host/path.
        // Only consider "://" before the path, query or fragment begins.
        int slash = firstDelimiter(iri, 0);
        return slash > 0 && iri.startsWith("://", slash - 1) ? slash + 2 : -1;
    }

    /** Returns the first slash, question mark or hash at or after start, or the length. */
    private static int firstDelimiter(String iri, int start) {
        for (int x = start; x < iri.length(); x++) {
            char ch = iri.charAt(x);
            if (ch == '/' || ch == '?' || ch == '#') {
                return x;
            }
        }
        return iri.length();
    }

    protected static String parent(String iri, int scheme) {
        int slash = iri.lastIndexOf('/');
        if (slash == -1) {
            slash = iri.lastIndexOf(':');
            if (slash != -1) {
                slash = slash + 1;
            }
        }
        if (slash != -1 && slash > scheme) {
            return iri.substring(0, slash);
        }
        return iri;
    }

    /**
     * Returns the scheme and authority components of the IRI.
     * 
     * @param iri to parse
     * @return the scheme and authority components
     */
    protected static String getSchemeAuthority(String iri) {
        if (iri == null) {
            return "";
        }
        // iri refers to root
        int start = getAuthorityStart(iri);
        if (start == -1) {
            if (schemeEnd(iri) < 0) {
                return "";
            }
            return iri.substring(0, firstDelimiter(iri, 0));
        }
        return iri.substring(0, firstDelimiter(iri, start));
    }

    /**
     * Returns the scheme of the IRI.
     * 
     * @param iri to parse
     * @return the scheme
     */
    public static String getScheme(String iri) {
        if (iri == null) {
            return "";
        }
        int end = schemeEnd(iri);
        return end < 0 ? "" : iri.substring(0, end);
    }

    @Override
    public String toString() {
        return this.value;
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.value);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null)
            return false;
        if (getClass() != obj.getClass())
            return false;
        AbsoluteIri other = (AbsoluteIri) obj;
        return Objects.equals(this.value, other.value);
    }

}
