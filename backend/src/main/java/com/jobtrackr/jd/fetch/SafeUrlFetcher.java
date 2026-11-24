package com.jobtrackr.jd.fetch;

import java.io.IOException;
import java.io.InputStream;
import java.net.IDN;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Fetches a user-supplied job posting URL without opening an SSRF hole.
 * A naive fetch would let a user make our server call http://169.254.169.254 (cloud credentials),
 * http://localhost:8080/actuator or anything else on the internal network. Defences:
 * <ul>
 *   <li>only http/https on default ports, no credentials in the URL;</li>
 *   <li>every resolved IP of the host must be public (no loopback, private, link-local, CGNAT, ULA...);</li>
 *   <li>redirects are followed manually (max 3) and every hop is re-validated;</li>
 *   <li>timeouts, a 2 MB body cap and an HTML/text content-type check.</li>
 * </ul>
 * Residual risk: DNS rebinding between our check and the HttpClient's own lookup. Closing it fully needs
 * connecting to the vetted IP directly or an egress proxy; acceptable for this project, noted in the LLD.
 */
@Component
public class SafeUrlFetcher {

    private static final int MAX_REDIRECTS = 3;
    private static final int MAX_BYTES = 2 * 1024 * 1024;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    /** Cheap syntactic checks done in the request thread, so obviously bad URLs fail fast with 400. */
    public URI validateSyntax(String url) {
        URI uri;
        try {
            uri = URI.create(url.strip());
        } catch (IllegalArgumentException e) {
            throw new JdImportException("The URL is not valid");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new JdImportException("Only http and https URLs are supported");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new JdImportException("The URL has no host");
        }
        if (uri.getUserInfo() != null) {
            throw new JdImportException("URLs with credentials are not allowed");
        }
        if (uri.getPort() != -1 && uri.getPort() != 80 && uri.getPort() != 443) {
            throw new JdImportException("Only the default http/https ports are allowed");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")
                || host.endsWith(".internal")) {
            throw new JdImportException("That host is not allowed");
        }
        return uri;
    }

    public String fetchHtml(String url) {
        URI uri = validateSyntax(url);
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            assertPublicHost(uri.getHost());
            HttpResponse<InputStream> response = send(uri);
            int status = response.statusCode();
            if (status >= 300 && status < 400) {
                String location = response.headers().firstValue("Location")
                        .orElseThrow(() -> new JdImportException("Redirect without a Location header"));
                closeQuietly(response.body());
                uri = validateSyntax(uri.resolve(location).toString());
                continue;
            }
            if (status != 200) {
                closeQuietly(response.body());
                throw new JdImportException("The job page answered with HTTP " + status
                        + ". Paste the job description text instead.");
            }
            String contentType = response.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT);
            if (!contentType.contains("text/html") && !contentType.contains("text/plain")) {
                closeQuietly(response.body());
                throw new JdImportException("The URL did not return a web page (" + contentType + ")");
            }
            return readLimited(response.body());
        }
        throw new JdImportException("Too many redirects");
    }

    void assertPublicHost(String host) {
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(IDN.toASCII(host));
        } catch (UnknownHostException e) {
            throw new JdImportException("Could not resolve host " + host);
        }
        for (InetAddress address : addresses) {
            if (!isPublic(address)) {
                throw new JdImportException("That host is not allowed");
            }
        }
    }

    static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] ip = address.getAddress();
        if (address instanceof Inet4Address) {
            int first = ip[0] & 0xff;
            int second = ip[1] & 0xff;
            boolean cgnat = first == 100 && second >= 64 && second <= 127;     // 100.64.0.0/10
            boolean reserved = first == 0 || first >= 240;                     // 0/8, 240/4
            boolean benchmark = first == 198 && (second == 18 || second == 19); // 198.18.0.0/15
            return !(cgnat || reserved || benchmark);
        }
        if (address instanceof Inet6Address) {
            boolean uniqueLocal = (ip[0] & 0xfe) == 0xfc;                      // fc00::/7
            boolean ipv4Mapped = isIpv4Mapped(ip);
            if (ipv4Mapped) {
                try {
                    byte[] v4 = {ip[12], ip[13], ip[14], ip[15]};
                    return isPublic(InetAddress.getByAddress(v4));
                } catch (UnknownHostException e) {
                    return false;
                }
            }
            return !uniqueLocal;
        }
        return false;
    }

    private static boolean isIpv4Mapped(byte[] ip) {
        for (int i = 0; i < 10; i++) {
            if (ip[i] != 0) {
                return false;
            }
        }
        return (ip[10] & 0xff) == 0xff && (ip[11] & 0xff) == 0xff;
    }

    private HttpResponse<InputStream> send(URI uri) {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "JobTrackr/0.1 (job description importer)")
                .header("Accept", "text/html,text/plain;q=0.9")
                .GET()
                .build();
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException e) {
            throw new JdImportException("Could not download the job page: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new JdImportException("Download interrupted");
        }
    }

    private static String readLimited(InputStream body) {
        try (InputStream in = body) {
            byte[] bytes = in.readNBytes(MAX_BYTES);
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new JdImportException("Could not read the job page");
        }
    }

    private static void closeQuietly(InputStream in) {
        try {
            in.close();
        } catch (IOException ignored) {
            // nothing useful to do
        }
    }
}
