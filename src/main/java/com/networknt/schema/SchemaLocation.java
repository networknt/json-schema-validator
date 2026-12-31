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

import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Objects;
import java.util.regex.Pattern;

import com.networknt.schema.path.NodePath;
import com.networknt.schema.path.PathType;
import com.networknt.schema.utils.Strings;

/**
 * The schema location is the canonical IRI of the schema object plus a JSON
 * Pointer fragment indicating the subschema that produced a result. In contrast
 * with the evaluation path, the schema location MUST NOT include by-reference
 * applicators such as $ref or $dynamicRef.
 */
public class SchemaLocation {
    private static final NodePath JSON_POINTER = new NodePath(PathType.JSON_POINTER);
    private static final NodePath ANCHOR = new NodePath(PathType.URI_REFERENCE);

    /**
     * Represents a relative schema location to the current document.
     */
    public static final SchemaLocation DOCUMENT = new SchemaLocation(null, JSON_POINTER);

    private final AbsoluteIri absoluteIri;
    private final NodePath fragment;

    private volatile String value = null; // computed lazily

    /**
     * Constructs a new {@link SchemaLocation}.
     * 
     * @param absoluteIri canonical absolute IRI of the schema object
     * @param fragment    the fragment
     */
    public SchemaLocation(AbsoluteIri absoluteIri, NodePath fragment) {
        this.absoluteIri = absoluteIri;
        this.fragment = fragment;
    }

    /**
     * Constructs a new {@link SchemaLocation}.
     * 
     * @param absoluteIri canonical absolute IRI of the schema object
     */
    public SchemaLocation(AbsoluteIri absoluteIri) {
        this(absoluteIri, JSON_POINTER);
    }

    /**
     * Gets the canonical absolute IRI of the schema object.
     * <p>
     * This is a unique identifier indicated by the $id property or id property in
     * Draft 4 and earlier. This does not have to be network accessible.
     *
     * @return the canonical absolute IRI of the schema object.
     */
    public AbsoluteIri getAbsoluteIri() {
        return this.absoluteIri;
    }

    /**
     * Gets the fragment.
     * 
     * @return the fragment
     */
    public NodePath getFragment() {
        return this.fragment;
    }

    /**
     * Appends the token to the fragment.
     * 
     * @param token the segment
     * @return a new schema location with the segment
     */
    public SchemaLocation append(String token) {
        return new SchemaLocation(this.absoluteIri, this.fragment.append(token));
    }

    /**
     * Appends the index to the fragment.
     * 
     * @param index the segment
     * @return a new schema location with the segment
     */
    public SchemaLocation append(int index) {
        return new SchemaLocation(this.absoluteIri, this.fragment.append(index));
    }

    /**
     * Parses a string representing an IRI of the schema location. Pointer-like
     * identifier fragments retain lenient tilde and UTF-8 decoding for compatibility.
     * Reference resolution validates JSON Pointer syntax separately.
     * 
     * @param iri the IRI
     * @return the schema location
     */
    public static SchemaLocation of(String iri) {
        if (iri == null) {
            return null;
        }
        if ("#".equals(iri)) {
            return DOCUMENT;
        }
        AbsoluteIri absoluteIri = null;
        NodePath fragment = JSON_POINTER;
        int index = iri.indexOf('#');
        if (index == -1) {
            absoluteIri = AbsoluteIri.of(iri);
        } else {
            absoluteIri = AbsoluteIri.of(iri.substring(0, index));
            if (iri.length() > index + 1) {
                fragment = Fragment.of(iri.substring(index + 1));
            }
        }
        return new SchemaLocation(absoluteIri, fragment);
    }

    /**
     * Resolves against a absolute IRI reference or fragment, with the same
     * identifier fragment decoding as {@link #of(String)}.
     * 
     * @param absoluteIriReferenceOrFragment to resolve
     * @return the resolved schema location
     */
    public SchemaLocation resolve(String absoluteIriReferenceOrFragment) {
        if (absoluteIriReferenceOrFragment == null) {
            return this;
        }
        if ("#".equals(absoluteIriReferenceOrFragment)) {
            return new SchemaLocation(this.getAbsoluteIri(), JSON_POINTER);
        }
        NodePath fragment = JSON_POINTER;
        int index = absoluteIriReferenceOrFragment.indexOf('#');
        AbsoluteIri absoluteIri = this.getAbsoluteIri();
        String part0 = index == -1 ? absoluteIriReferenceOrFragment
                : absoluteIriReferenceOrFragment.substring(0, index);
        if (absoluteIri != null) {
            if (!part0.isEmpty()) {
                absoluteIri = absoluteIri.resolve(part0);
            }
        } else {
            absoluteIri = AbsoluteIri.of(part0);
        }
        if (index != -1) {
            if (absoluteIriReferenceOrFragment.length() > index + 1) {
                String part1 = absoluteIriReferenceOrFragment.substring(index + 1);
                if (!part1.isEmpty()) {
                    fragment = Fragment.of(part1);
                }
            }
        }
        return new SchemaLocation(absoluteIri, fragment);
    }

    /**
     * Resolves against a absolute IRI reference or fragment.
     * 
     * @param schemaLocation                 the parent
     * @param absoluteIriReferenceOrFragment to resolve
     * @return the resolved schema location
     */
    public static String resolve(SchemaLocation schemaLocation, String absoluteIriReferenceOrFragment) {
        if ("#".equals(absoluteIriReferenceOrFragment)) {
            return schemaLocation.getAbsoluteIri().toString() + "#";
        }
        int index = absoluteIriReferenceOrFragment.indexOf('#');
        AbsoluteIri absoluteIri = schemaLocation.getAbsoluteIri();
        String part0 = index == -1 ? absoluteIriReferenceOrFragment
                : absoluteIriReferenceOrFragment.substring(0, index);
        String resolved = part0;
        if (absoluteIri != null) {
            if (!part0.isEmpty()) {
                resolved = absoluteIri.resolve(part0).toString();
            } else {
                resolved = absoluteIri.toString();
            }
        }
        String part1 = "";
        if (index != -1) {
            if (absoluteIriReferenceOrFragment.length() > index + 1) {
                part1 = absoluteIriReferenceOrFragment.substring(index + 1);
            }
        }
        if (!part1.isEmpty()) {
            resolved = resolved + "#" + part1;
        } else {
            resolved = resolved + "#";
        }
        return resolved;
    }

    /**
     * The fragment can be a JSON pointer to the document or an anchor.
     */
    public static class Fragment {
        /** An array index as in RFC 6901, short enough to fit an int */
        private static final Pattern INDEX = Pattern.compile("0|[1-9][0-9]{0,8}");

        private static String percentDecode(String value, CodingErrorAction malformedInput) {
            int first = value.indexOf('%');
            if (first < 0) {
                return value;
            }
            StringBuilder decoded = new StringBuilder(value.length()).append(value, 0, first);
            ByteBuffer bytes = ByteBuffer.allocate((value.length() - first) / 3);
            CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder().onMalformedInput(malformedInput);
            for (int i = first; i < value.length();) {
                if (value.charAt(i) != '%') {
                    decoded.append(value.charAt(i++));
                    continue;
                }
                bytes.clear();
                // Even a URI path must contain exactly two ASCII hex digits per escape.
                do {
                    if (i + 2 >= value.length()) {
                        throw new IllegalArgumentException("Incomplete percent escape");
                    }
                    bytes.put((byte) HexFormat.fromHexDigits(value, i + 1, i + 3));
                    i += 3;
                } while (i < value.length() && value.charAt(i) == '%');
                bytes.flip();
                try {
                    decoded.append(decoder.decode(bytes));
                } catch (CharacterCodingException e) {
                    throw new IllegalArgumentException("Invalid UTF-8 in fragment", e);
                }
            }
            return decoded.toString();
        }

        static boolean startsWithPointer(String value) {
            return value.startsWith("/") || value.regionMatches(true, 0, "%2F", 0, 3);
        }

        // Only for checking whether a malformed bare pointer could name a local
        // node. A replacement character must never select a node for the caller.
        static String decodePointerCandidate(String value) {
            return percentDecode(value, CodingErrorAction.REPLACE);
        }

        static String decodePointer(String value) {
            String pointer = percentDecode(value, CodingErrorAction.REPORT);
            // RFC 6901 allows only ~0 and ~1 as escapes within a reference token.
            for (int i = pointer.indexOf('~'); i >= 0; i = pointer.indexOf('~', i + 2)) {
                if (i + 1 == pointer.length() || (pointer.charAt(i + 1) != '0' && pointer.charAt(i + 1) != '1')) {
                    throw new IllegalArgumentException("Invalid JSON Pointer escape");
                }
            }
            return pointer;
        }

        /**
         * Parses a schema location fragment. Historically, pointer-like identifier
         * fragments accepted bare tildes and malformed UTF-8.
         *
         * @param fragmentString the fragment
         * @return the path
         */
        public static NodePath of(String fragmentString) {
            return parse(fragmentString, false);
        }

        /**
         * Parses a reference fragment, checking JSON Pointer escapes and UTF-8.
         *
         * @param fragmentString the reference fragment
         * @return the path
         */
        public static NodePath ofReference(String fragmentString) {
            return parse(fragmentString, true);
        }

        private static NodePath parse(String fragmentString, boolean strict) {
            if (fragmentString.startsWith("#")) {
                fragmentString = fragmentString.substring(1);
            }
            boolean jsonPointer = startsWithPointer(fragmentString);
            NodePath fragment = jsonPointer ? JSON_POINTER : ANCHOR;
            // Decode the URI fragment before interpreting JSON Pointer delimiters.
            if (jsonPointer) {
                fragmentString = strict ? decodePointer(fragmentString)
                        : URLDecoder.decode(fragmentString.replace("+", "%2B"), StandardCharsets.UTF_8);
            }
            String[] fragmentParts = Strings.split(fragmentString, '/');
            for (int i = jsonPointer ? 1 : 0; i < fragmentParts.length; i++) {
                String token = fragmentParts[i];
                if (jsonPointer && INDEX.matcher(token).matches()) {
                    fragment = fragment.append(Integer.parseInt(token));
                } else {
                    if (jsonPointer && token.contains("~")) {
                        token = token.replace("~1", "/").replace("~0", "~");
                    }
                    fragment = fragment.append(token);
                }
            }
            return fragment;
        }

        /**
         * Determine if the string is a fragment.
         * 
         * @param fragmentString to evaluate
         * @return true if it is a fragment
         */
        public static boolean isFragment(String fragmentString) {
            return fragmentString.startsWith("#");
        }

        /**
         * Determine if the string is a JSON Pointer fragment.
         * 
         * @param fragmentString to evaluate
         * @return true if it is a JSON Pointer fragment
         */
        public static boolean isJsonPointerFragment(String fragmentString) {
            return fragmentString.startsWith("#/")
                    || fragmentString.regionMatches(true, 0, "#%2F", 0, 4);
        }

        /**
         * Determine if the string is an anchor fragment.
         * 
         * @param fragmentString to evaluate
         * @return true if it is an anchor fragment
         */
        public static boolean isAnchorFragment(String fragmentString) {
            return isFragment(fragmentString) && !isDocumentFragment(fragmentString)
                    && !isJsonPointerFragment(fragmentString);
        }

        /**
         * Determine if the string is a fragment referencing the document.
         * 
         * @param fragmentString to evaluate
         * @return true if it is a fragment
         */
        public static boolean isDocumentFragment(String fragmentString) {
            return "#".equals(fragmentString);
        }
    }

    /**
     * Returns a builder for building {@link SchemaLocation}.
     * 
     * @return the builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for building {@link SchemaLocation}.
     */
    public static class Builder {
        private AbsoluteIri absoluteIri;
        private NodePath fragment = JSON_POINTER;

        /**
         * Sets the canonical absolute IRI of the schema object.
         * <p>
         * This is a unique identifier indicated by the $id property or id property in
         * Draft 4 and earlier. This does not have to be network accessible.
         *
         * @param absoluteIri the canonical IRI of the schema object
         * @return the builder
         */
        protected Builder absoluteIri(AbsoluteIri absoluteIri) {
            this.absoluteIri = absoluteIri;
            return this;
        }

        /**
         * Sets the canonical absolute IRI of the schema object.
         * <p>
         * This is a unique identifier indicated by the $id property or id property in
         * Draft 4 and earlier. This does not have to be network accessible.
         *
         * @param absoluteIri the canonical IRI of the schema object
         * @return the builder
         */
        protected Builder absoluteIri(String absoluteIri) {
            return absoluteIri(AbsoluteIri.of(absoluteIri));
        }

        /**
         * Sets the fragment.
         * 
         * @param fragment the fragment
         * @return the builder
         */
        protected Builder fragment(NodePath fragment) {
            this.fragment = fragment;
            return this;
        }

        /**
         * Sets the fragment.
         * 
         * @param fragment the fragment
         * @return the builder
         */
        protected Builder fragment(String fragment) {
            return fragment(Fragment.of(fragment));
        }

        /**
         * Builds a {@link SchemaLocation}.
         * 
         * @return the schema location
         */
        public SchemaLocation build() {
            return new SchemaLocation(absoluteIri, fragment);
        }

    }

    /**
     * Formats this location using the requested path type for the fragment.
     * <p>
     * Schema locations are stored as JSON Pointer fragments. Validation messages
     * can request a different representation through {@link SchemaRegistryConfig}.
     *
     * @param pathType the path type to use for the fragment
     * @return the formatted location
     */
    public String toString(PathType pathType) {
        if (pathType == null || this.fragment == null || pathType == this.fragment.getPathType()) {
            return toString();
        }
        // Anchors keep their URI-reference identity. Only JSON Pointer fragments convert.
        if (PathType.URI_REFERENCE.equals(this.fragment.getPathType())) {
            return toString();
        }
        String fragmentText = formatFragment(pathType);
        if (this.absoluteIri == null) {
            return fragmentText;
        }
        if (fragmentText.startsWith("$")) {
            return this.absoluteIri + fragmentText;
        }
        return this.absoluteIri + "#" + fragmentText;
    }

    private String formatFragment(PathType pathType) {
        StringBuilder currentPath = new StringBuilder(pathType.getRoot());
        int count = this.fragment.getNameCount();
        for (int i = 0; i < count; i++) {
            Object element = this.fragment.getElement(i);
            if (element instanceof Number) {
                pathType.append(currentPath, ((Number) element).intValue());
            } else {
                String token = element == null ? "" : element.toString();
                pathType.append(currentPath, token);
            }
        }
        return currentPath.toString();
    }

    @Override
    public String toString() {
        if (this.value == null) {
            if (this.absoluteIri != null && this.fragment == null) {
                this.value = this.absoluteIri.toString();
            } else {
                StringBuilder result = new StringBuilder();
                if (this.absoluteIri != null) {
                    result.append(this.absoluteIri);
                }
                result.append("#");
                if (this.fragment != null) {
                    result.append(this.fragment);
                }
                this.value = result.toString();
            }
        }
        return this.value;
    }

    @Override
    public int hashCode() {
        return Objects.hash(fragment, absoluteIri);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null)
            return false;
        if (getClass() != obj.getClass())
            return false;
        SchemaLocation other = (SchemaLocation) obj;
        return Objects.equals(fragment, other.fragment) && Objects.equals(absoluteIri, other.absoluteIri);
    }
}
