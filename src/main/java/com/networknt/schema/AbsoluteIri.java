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
        if (schemeEnd(iri) >= 0) {
            // IRI is absolute
            return iri;
        } else {
            // IRI is relative to this
            if (parent == null) {
                return iri;
            }
            if (iri.startsWith("//")) {
                // IRI is a network-path reference, relative to this scheme
                String scheme = getScheme(parent);
                return scheme.isEmpty() ? iri : scheme + ":" + iri;
            } else if (iri.startsWith("/")) {
                // IRI is relative to this root
                return getSchemeAuthority(parent) + iri;
            } else {
                // IRI is relative to this path
                String base = parent;
                int authorityStart = getAuthorityStart(parent);
                // Protect both slashes of "//", but allow the path to start
                // immediately after them when the authority is empty.
                int boundary = authorityStart >= 0 ? authorityStart - 1 : Math.max(0, schemeEnd(parent));
                base = parent(base, boundary);

                String[] iriParts = Strings.split(iri, '/');
                for (int x = 0; x < iriParts.length; x++) {
                    if ("..".equals(iriParts[x])) {
                        base = parent(base, boundary);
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
     * Returns the index of the authority, after "://" or a leading "//".
     *
     * @param iri to parse
     * @return the index of the authority, or -1 if there is no authority
     */
    private static int getAuthorityStart(String iri) {
        if (iri.startsWith("//")) {
            return 2;
        }
        int end = schemeEnd(iri);
        return end >= 0 && iri.startsWith("//", end + 1) ? end + 3 : -1;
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
