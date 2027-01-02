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

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.function.Supplier;

import com.networknt.schema.AbsoluteIri;

/**
 * Loads from classpath.
 */
public class ClasspathResourceLoader implements ResourceLoader {
    private static class Holder {
        private static final ClasspathResourceLoader INSTANCE = new ClasspathResourceLoader();
    }

    public static ClasspathResourceLoader getInstance() {
        return Holder.INSTANCE;
    }

    private final Supplier<ClassLoader> classLoaderSource;

    /** Whether to fall back to this library's own class loader when the default source misses. */
    private final boolean fallbackToOwnClassLoader;

    /**
     * Constructor.
     */
    public ClasspathResourceLoader() {
        this(ClasspathResourceLoader::getClassLoader, true);
    }

    /**
     * Constructor.
     *
     * @param classLoaderSource the class loader source
     */
    public ClasspathResourceLoader(Supplier<ClassLoader> classLoaderSource) {
        this(classLoaderSource, false);
    }

    private ClasspathResourceLoader(Supplier<ClassLoader> classLoaderSource, boolean fallbackToOwnClassLoader) {
        this.classLoaderSource = classLoaderSource;
        this.fallbackToOwnClassLoader = fallbackToOwnClassLoader;
    }

    @Override
    public InputStreamSource getResource(AbsoluteIri absoluteIri) {
        String iri = absoluteIri != null ? absoluteIri.toString() : "";
        String name = null;
        if (iri.startsWith("classpath:")) {
            name = iri.substring(10);
        } else if (iri.startsWith("resource:")) {
            name = iri.substring(9);
        }
        if (name != null) {
            ClassLoader classLoader = this.classLoaderSource.get();
            if (name.startsWith("//")) {
                name = name.substring(2);
            }
            String resource = name;
            return () -> {
                // Some class loaders return a directory listing for a root or directory path.
                String lastSegment = resource.substring(resource.lastIndexOf('/') + 1);
                if (lastSegment.isEmpty() || lastSegment.equals(".") || lastSegment.equals("..")) {
                    throw new FileNotFoundException(iri);
                }
                InputStream result = classLoader.getResourceAsStream(resource);
                if (result == null && resource.startsWith("/")) {
                    result = classLoader.getResourceAsStream(resource.substring(1));
                }
                if (result == null && this.fallbackToOwnClassLoader) {
                    // In OSGi the thread-context class loader is often non-null but cannot see this
                    // library's bundled resources; retry with the library's own class loader.
                    ClassLoader ownClassLoader = ResourceLoader.class.getClassLoader();
                    if (ownClassLoader != null && ownClassLoader != classLoader) {
                        result = ownClassLoader.getResourceAsStream(resource);
                        if (result == null && resource.startsWith("/")) {
                            result = ownClassLoader.getResourceAsStream(resource.substring(1));
                        }
                    }
                }
                if (result == null) {
                    throw new FileNotFoundException(iri);
                }
                return result;
            };
        }
        return null;
    }

    protected static ClassLoader getClassLoader() {
        ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
        if (classLoader == null) {
            classLoader = ResourceLoader.class.getClassLoader();
        }
        return classLoader;
    }
}
