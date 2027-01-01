/*
 * Copyright (c) 2016 Network New Technologies Inc.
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

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.util.function.Predicate;

import com.networknt.schema.AbsoluteIri;
import com.networknt.schema.Error;
import com.networknt.schema.InvalidSchemaException;
import com.networknt.schema.utils.AbsoluteIris;

/**
 * Loads resources using the URL protocols supported by the runtime. Register
 * this loader explicitly only for trusted resource locations.
 */
public class IriResourceLoader implements ResourceLoader {
    private static class Holder {
        private static final IriResourceLoader INSTANCE = new IriResourceLoader();
    }
    
    public static IriResourceLoader getInstance() {
        return Holder.INSTANCE;
    }

    static final IriResourceLoader HTTP_ONLY = new IriResourceLoader(null, true);

    private final Predicate<AbsoluteIri> redirectFilter;
    private final boolean httpOnly;

    /**
     * Creates a loader that follows redirects to any http or https target.
     */
    public IriResourceLoader() {
        this(null);
    }

    /**
     * Creates a loader that follows a redirect only to a target that the filter accepts.
     * <p>
     * A {@link SchemaLoader} with allow or block predicates loads through an {@code IriResourceLoader}, such as
     * {@link #getInstance()}, with a filter that also requires its predicates to accept the target, so that a
     * redirect cannot load a schema that it would refuse to load directly. It cannot do this for a subclass, so a
     * subclass used with those predicates must pass the filter itself. The filter is tested with the target without
     * its fragment.
     *
     * @param redirectFilter tested with each redirect target before it is requested; null accepts any target
     */
    public IriResourceLoader(Predicate<AbsoluteIri> redirectFilter) {
        this(redirectFilter, false);
    }

    private IriResourceLoader(Predicate<AbsoluteIri> redirectFilter, boolean httpOnly) {
        this.redirectFilter = redirectFilter;
        this.httpOnly = httpOnly;
    }

    IriResourceLoader withRedirectFilter(Predicate<AbsoluteIri> filter) {
        return new IriResourceLoader(this.redirectFilter == null ? filter : this.redirectFilter.and(filter), this.httpOnly);
    }

    /**
     * Gets the filter for redirect targets.
     *
     * @return the filter, or null if any target is accepted
     */
    public Predicate<AbsoluteIri> getRedirectFilter() {
        return this.redirectFilter;
    }

    @Override
    public InputStreamSource getResource(AbsoluteIri absoluteIri) {
        if (this.httpOnly) {
            String scheme = absoluteIri.getScheme();
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) {
                return null;
            }
        }
        URI uri = toURI(absoluteIri);
        URL url = toURL(uri);
        return () -> {
            URLConnection conn = url.openConnection();
            return this.openConnectionCheckRedirects(conn);
        };
    }

    /**
     * Converts an AbsoluteIRI to a URI.
     * <p>
     * Internationalized domain names will be converted using java.net.IDN.toASCII.
     * 
     * @param absoluteIri the absolute IRI
     * @return the URI
     */
    protected URI toURI(AbsoluteIri absoluteIri) {
        return URI.create(AbsoluteIris.toUri(absoluteIri));
    }

    /**
     * Converts a URI to a URL.
     * <p>
     * This will throw if the URI is not a valid URL. For instance if the URI is not
     * absolute.
     * 
     * @param uri the URL
     * @return the URL
     */
    protected URL toURL(URI uri) {
        try {
            return uri.toURL();
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException(e);
        }
    }

    // https://www.cs.mun.ca/java-api-1.5/guide/deployment/deployment-guide/upgrade-guide/article-17.html
    protected InputStream openConnectionCheckRedirects(URLConnection c) throws IOException {
        boolean redir;
        int redirects = 0;
        InputStream in = null;
        do {
            if (c instanceof HttpURLConnection) {
                ((HttpURLConnection) c).setInstanceFollowRedirects(false);
            }
            // We want to open the input stream before getting headers
            // because getHeaderField() et al swallow IOExceptions.
            in = c.getInputStream();
            redir = false;
            if (c instanceof HttpURLConnection) {
                HttpURLConnection http = (HttpURLConnection) c;
                int stat = http.getResponseCode();
                if (stat >= 300 && stat <= 307 && stat != 306 && stat != HttpURLConnection.HTTP_NOT_MODIFIED) {
                    URL base = http.getURL();
                    String loc = http.getHeaderField("Location");
                    URL target = null;
                    if (loc != null) {
                        target = new URL(base, loc);
                    }
                    http.disconnect();
                    // Redirection should be allowed only for HTTP and HTTPS
                    // and should be limited to 5 redirections at most.
                    if (target == null) {
                        throw new SecurityException("Redirect from " + base + " has no Location header");
                    }
                    if (!(target.getProtocol().equals("http") || target.getProtocol().equals("https"))) {
                        throw new SecurityException("Redirect from " + base + " to " + target + " is not http or https");
                    }
                    if (redirects >= 5) {
                        throw new SecurityException("Maximum number of redirects exceeded");
                    }
                    // HTTP does not send the fragment, and an AbsoluteIri has none, as for a direct reference
                    String targetString = target.toString();
                    int hash = targetString.indexOf('#');
                    AbsoluteIri targetIri = AbsoluteIri.of(hash == -1 ? targetString : targetString.substring(0, hash));
                    if (this.redirectFilter != null && !this.redirectFilter.test(targetIri)) {
                        throw new InvalidSchemaException(Error.builder()
                                .message("Schema from ''{0}'' is not allowed to be loaded.").arguments(targetIri)
                                .build());
                    }
                    redir = true;
                    c = target.openConnection();
                    redirects++;
                }
            }
        } while (redir);
        return in;
    }
}
