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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.networknt.schema.path.NodePath;
import com.networknt.schema.path.PathType;

class NodePathTest {

    @Test
    void getNameCount() {
        NodePath root = new NodePath(PathType.JSON_POINTER);
        NodePath path = root.append("hello").append("world");
        assertEquals(2, path.getNameCount());
    }

    @Test
    void getName() {
        NodePath root = new NodePath(PathType.JSON_POINTER);
        NodePath path = root.append("hello").append("world");
        assertEquals("hello", path.getName(0));
        assertEquals("world", path.getName(1));
        assertEquals("world", path.getName(-1));
        assertThrows(IllegalArgumentException.class, () -> path.getName(2));
    }

    @Test
    void compareTo() {
        NodePath root = new NodePath(PathType.JSON_POINTER);
        NodePath a = root.append("a");
        NodePath aa = a.append("a");

        NodePath b = root.append("b");
        NodePath bb = b.append("b");
        NodePath b1 = b.append(1);
        NodePath bbb = bb.append("b");

        NodePath c = root.append("c");
        NodePath cc = c.append("c");

        List<NodePath> paths = new ArrayList<>();
        paths.add(cc);
        paths.add(aa);
        paths.add(bb);

        paths.add(b1);

        paths.add(bbb);

        paths.add(b);
        paths.add(a);
        paths.add(c);

        Collections.sort(paths);

        String[] result = paths.stream().map(Object::toString).collect(Collectors.toList()).toArray(new String[0]);

        assertArrayEquals(new String[] { "/a", "/b", "/c", "/a/a", "/b/1", "/b/b", "/c/c", "/b/b/b" }, result);
    }

    @Test
    void equalsEquals() {
        NodePath root = new NodePath(PathType.JSON_POINTER);
        NodePath a1 = root.append("a");
        NodePath a2 = root.append("a");
        assertEquals(a1, a2);
    }

    @Test
    void hashCodeEquals() {
        NodePath root = new NodePath(PathType.JSON_POINTER);
        NodePath a1 = root.append("a");
        NodePath a2 = root.append("a");
        assertEquals(a1.hashCode(), a2.hashCode());
    }

    @Test
    void getPathType() {
        NodePath root = new NodePath(PathType.JSON_POINTER);
        assertEquals(PathType.JSON_POINTER, root.getPathType());
    }

    @Test
    void getElement() {
        NodePath root = new NodePath(PathType.JSON_PATH);
        NodePath path = root.append("hello").append(1).append("world");
        assertEquals("hello", path.getElement(0));
        assertEquals(Integer.valueOf(1), path.getElement(1));
        assertEquals("world", path.getElement(2));
        assertEquals("world", path.getElement(-1));
        assertEquals("$.hello[1].world", path.toString());
        assertThrows(IllegalArgumentException.class, () -> path.getName(3));
    }
    
    @Test
    void startsWith() {
        NodePath root = new NodePath(PathType.JSON_PATH);
        NodePath path = root.append("items");
        NodePath other = root.append("unevaluatedItems");
        assertTrue(path.startsWith(other.getParent()));

        path = root.append("allOf").append(0).append("items");
        other = root.append("allOf").append(1).append("unevaluatedItems");
        assertFalse(path.startsWith(other.getParent()));

        path = root.append("allOf").append(0).append("items");
        other = root.append("allOf").append(0).append("unevaluatedItems");
        assertTrue(path.startsWith(other.getParent()));
        
        path = root.append("items");
        other = root.append("items").append(0);
        assertTrue(path.startsWith(other.getParent()));
        
        path = root.append("allOf");
        other = root.append("allOf").append(0).append("items");
        assertFalse(path.startsWith(other.getParent()));
    }

    @ParameterizedTest
    @EnumSource(PathType.class)
    void compareToDistinguishesArrayIndexesAndPropertyNames(PathType type) {
        NodePath root = new NodePath(type);
        NodePath arrayIndex = root.append(0);
        NodePath property = root.append("0");
        assertNotEquals(arrayIndex, property);
        assertNotEquals(0, arrayIndex.compareTo(property));
        assertEquals(-Integer.signum(arrayIndex.compareTo(property)), Integer.signum(property.compareTo(arrayIndex)));

        Map<NodePath, String> sorted = new TreeMap<>();
        sorted.put(arrayIndex.append("name"), "array");
        sorted.put(property.append("name"), "object");
        assertEquals(2, sorted.size());
        assertEquals("array", sorted.get(root.append(0).append("name")));
        assertEquals("object", sorted.get(root.append("0").append("name")));
    }

    @Test
    void compareToDistinguishesPathTypes() {
        List<NodePath> paths = new ArrayList<>();
        for (PathType type : PathType.values()) {
            NodePath root = new NodePath(type);
            paths.add(root);
            paths.add(root.append("name"));
        }
        assertEquals(new HashSet<>(paths), new TreeSet<>(paths));
        assertEquals(paths.size(), new TreeSet<>(paths).size());
    }

    @Test
    void compareToPreservesExistingNameAndDepthOrdering() {
        NodePath root = new NodePath(PathType.JSON_POINTER);
        assertTrue(root.append(10).compareTo(root.append(2)) < 0);
        assertTrue(root.append("z").compareTo(root.append("a").append("a")) < 0);
        // A collision in an ancestor must not override the ordering of later names.
        assertTrue(root.append(0).append("z").compareTo(root.append("0").append("a")) > 0);
        NodePath legacy = new NodePath(PathType.LEGACY);
        assertTrue(root.append("a").compareTo(legacy.append("z")) < 0);
    }

    private static class Root extends NodePath {
        private final int id;

        Root(int id) {
            super(PathType.JSON_POINTER);
            this.id = id;
        }

        @Override
        public int compareTo(NodePath other) {
            return other instanceof Root ? Integer.compare(this.id, ((Root) other).id) : super.compareTo(other);
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof Root && this.id == ((Root) obj).id;
        }

        @Override
        public int hashCode() {
            return Integer.hashCode(this.id);
        }
    }

    @Test
    void compareToPreservesCustomRootOrdering() {
        NodePath first = new Root(1).append("id");
        NodePath second = new Root(2).append("id");
        assertNotEquals(first, second);
        assertTrue(first.compareTo(second) < 0);
        assertTrue(second.compareTo(first) > 0);
        assertEquals(2, new TreeSet<>(List.of(first, second)).size());

        // Preserve root ordering even when descendant names would sort differently.
        NodePath nestedFirst = first.append("z");
        NodePath nestedSecond = second.append("a");
        assertTrue(nestedFirst.compareTo(nestedSecond) < 0);
        assertTrue(nestedSecond.compareTo(nestedFirst) > 0);
        Map<NodePath, String> sorted = new TreeMap<>();
        sorted.put(nestedFirst, "first");
        sorted.put(nestedSecond, "second");
        assertEquals(List.of(nestedFirst, nestedSecond), new ArrayList<>(sorted.keySet()));

        NodePath equivalent = new Root(1).append("id");
        assertEquals(first, equivalent);
        assertEquals(0, first.compareTo(equivalent));
    }

    @Test
    void compareToIsConsistentForMixedPaths() {
        List<NodePath> paths = new ArrayList<>();
        for (PathType type : PathType.values()) {
            NodePath root = new NodePath(type);
            Collections.addAll(paths, root, root.append(""), root.append("0"), root.append(0), root.append("01"),
                    root.append(10), root.append("10"), root.append("a"), root.append(0).append("x"),
                    root.append("0").append("x"), root.append("0").append(0), root.append(0).append("0"),
                    new NodePath(type).append(0));
        }
        for (NodePath left : paths) {
            for (NodePath right : paths) {
                int comparison = left.compareTo(right);
                assertEquals(left.equals(right), comparison == 0);
                assertEquals(-Integer.signum(comparison), Integer.signum(right.compareTo(left)));
                int previousOrder = Integer.compare(left.getNameCount(), right.getNameCount());
                for (int i = 0; previousOrder == 0 && i < left.getNameCount(); i++) {
                    previousOrder = left.getName(i).compareTo(right.getName(i));
                }
                if (previousOrder != 0) {
                    assertEquals(Integer.signum(previousOrder), Integer.signum(comparison));
                }
            }
        }
        TreeSet<NodePath> sorted = new TreeSet<>(paths);
        assertEquals(new HashSet<>(paths), sorted);
        List<NodePath> ordered = new ArrayList<>(sorted);
        for (int i = 0; i < ordered.size(); i++) {
            for (int j = i + 1; j < ordered.size(); j++) {
                assertTrue(ordered.get(i).compareTo(ordered.get(j)) < 0);
            }
        }
    }
}
