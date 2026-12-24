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

    /**
     * Determines if the iri is absolute or relative.
     *
     * @param iri to determine
     * @return true if absolute
     */
    private static boolean isAbsoluteIri(String iri) {
        int length = iri.length();
        for (int x = 0; x < length; x++) {
            char ch = iri.charAt(x);
            if (ch == ':') {
                // if the first segment is relative with a colon it must be a dot path segment
                // ie. ./foo:bar
                return true;
            } else if (ch == '/' || ch == '?' || ch == '#') {
                return false;
            }
        }
        return false;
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
        if (isAbsoluteIri(iri)) {
            // IRI is absolute
            return removeDotSegmentsFromAbsoluteIri(iri);
        } else {
            // IRI is relative to this
            if (parent == null) {
                return iri;
            }
            if (iri.startsWith("//")) {
                // IRI is a network-path reference, relative to this scheme
                String scheme = getScheme(parent);
                String reference = removeDotSegmentsAfterAuthority(iri, 2);
                return scheme.isEmpty() ? reference : scheme + ":" + reference;
            } else if (iri.startsWith("/")) {
                // IRI is relative to this root
                return getSchemeAuthority(parent) + removeDotSegments(iri);
            } else {
                // IRI is relative to this path
                String base = parent;
                int scheme = getAuthorityStart(parent);
                if (scheme == -1) {
                    scheme = parent.indexOf(':');
                    if (scheme == -1) {
                        scheme = 0;
                    }
                }
                base = parent(base, scheme);

                String[] iriParts = Strings.split(iri, '/');
                for (int x = 0; x < iriParts.length; x++) {
                    if ("..".equals(iriParts[x])) {
                        base = parent(base, scheme);
                    } else if (".".equals(iriParts[x])) {
                        // skip
                    } else {
                        if (base.endsWith(":")) {
                            if (parent.length() > base.length() && parent.charAt(base.length()) == '/') {
                                base = base + "/" + iriParts[x];
                            } else {
                                base = base + iriParts[x];
                            }
                        } else {
                            base = base + "/" + iriParts[x];
                        }
                    }
                }
                return base;
            }
        }
    }
    
    /**
     * Removes the "." and ".." segments of an absolute path, as in RFC 3986 section
     * 5.2.4. A query or fragment after the path is kept as it is.
     *
     * @param path the path, starting with "/"
     * @return the path without dot segments
     */
    static String removeDotSegments(String path) {
        int end = path.length();
        for (int x = 0; x < path.length(); x++) {
            char ch = path.charAt(x);
            if (ch == '?' || ch == '#') {
                end = x;
                break;
            }
        }
        String input = path.substring(0, end);
        if (!input.contains("/.")) {
            return path;
        }
        StringBuilder output = new StringBuilder();
        while (!input.isEmpty()) {
            if (input.startsWith("/./")) {
                input = input.substring(2);
            } else if (input.equals("/.")) {
                input = "/";
            } else if (input.startsWith("/../") || input.equals("/..")) {
                input = input.length() == 3 ? "/" : input.substring(3);
                int last = output.lastIndexOf("/");
                output.setLength(last == -1 ? 0 : last);
            } else {
                int next = input.indexOf('/', 1);
                if (next == -1) {
                    next = input.length();
                }
                output.append(input, 0, next);
                input = input.substring(next);
            }
        }
        return output + path.substring(end);
    }

    /**
     * Removes the "." and ".." segments of the path of an absolute IRI with a
     * hierarchical path, that is "scheme://authority/path" or "scheme:/path".
     * Other absolute IRIs, such as "urn:example:a" or "classpath:schema/a.json",
     * are returned as they are.
     *
     * @param iri the absolute IRI
     * @return the IRI without dot segments in its path
     */
    static String removeDotSegmentsFromAbsoluteIri(String iri) {
        String scheme = getScheme(iri);
        if (scheme.isEmpty()) {
            return iri;
        }
        int pathStart = scheme.length() + 1;
        if (iri.startsWith("//", pathStart)) {
            return removeDotSegmentsAfterAuthority(iri, pathStart + 2);
        } else if (iri.startsWith("/", pathStart)) {
            return iri.substring(0, pathStart) + removeDotSegments(iri.substring(pathStart));
        }
        return iri;
    }

    /**
     * Removes the "." and ".." segments of the path after the authority that starts
     * at the given index. The authority ends at the first "/", "?" or "#", and only
     * a path starting with "/" is changed.
     *
     * @param iri            the IRI
     * @param authorityStart the index of the authority
     * @return the IRI without dot segments in its path
     */
    private static String removeDotSegmentsAfterAuthority(String iri, int authorityStart) {
        int authorityEnd = getAuthorityEnd(iri, authorityStart);
        if (authorityEnd < iri.length() && iri.charAt(authorityEnd) == '/') {
            return iri.substring(0, authorityEnd) + removeDotSegments(iri.substring(authorityEnd));
        }
        return iri;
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
        int index = iri.indexOf("://");
        return index == -1 ? -1 : index + 3;
    }

    /**
     * Returns the index of the first "/", "?" or "#" from the start of the authority.
     *
     * @param iri            to parse
     * @param authorityStart the index of the authority
     * @return the index where the authority ends
     */
    private static int getAuthorityEnd(String iri, int authorityStart) {
        for (int x = authorityStart; x < iri.length(); x++) {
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
            int end = iri.indexOf('/');
            return end != -1 ? iri.substring(0, end) : iri;
        }
        return iri.substring(0, getAuthorityEnd(iri, start));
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
        // RFC 3986 section 3.1: scheme = ALPHA *( ALPHA / DIGIT / "+" / "-" / "." )
        int start = iri.indexOf(':');
        if (start < 1 || !isAsciiLetter(iri.charAt(0))) {
            return "";
        }
        for (int x = 1; x < start; x++) {
            char ch = iri.charAt(x);
            if (!isAsciiLetter(ch) && !(ch >= '0' && ch <= '9') && ch != '+' && ch != '-' && ch != '.') {
                return "";
            }
        }
        return iri.substring(0, start);
    }

    private static boolean isAsciiLetter(char ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z');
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
