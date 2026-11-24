package com.jobtrackr.jd.fetch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SafeUrlFetcherTest {

    private final SafeUrlFetcher fetcher = new SafeUrlFetcher();

    @ParameterizedTest
    @ValueSource(strings = {
            "file:///etc/passwd",
            "ftp://example.com/job",
            "http://localhost:8080/actuator",
            "http://api.localhost/",
            "http://metadata.google.internal/",
            "http://user:pass@example.com/job",
            "http://example.com:22/",
            "gopher://example.com"
    })
    void rejectsDangerousUrlsUpFront(String url) {
        assertThatThrownBy(() -> fetcher.validateSyntax(url)).isInstanceOf(JdImportException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "127.0.0.1", "10.1.2.3", "172.16.0.1", "192.168.1.1", "169.254.169.254", "100.64.0.1",
            "0.0.0.0", "::1", "fd00::1", "fe80::1", "::ffff:127.0.0.1"
    })
    void privateAndSpecialAddressesAreNotPublic(String ip) throws Exception {
        assertThat(SafeUrlFetcher.isPublic(InetAddress.getByName(ip))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"8.8.8.8", "1.1.1.1", "2606:4700:4700::1111"})
    void publicAddressesAreAllowed(String ip) throws Exception {
        assertThat(SafeUrlFetcher.isPublic(InetAddress.getByName(ip))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"127.0.0.1", "10.0.0.5"})
    void ipLiteralsPointingInsideAreRejectedBeforeAnyRequest(String ip) {
        assertThatThrownBy(() -> fetcher.fetchHtml("http://" + ip + "/jobs/1"))
                .isInstanceOf(JdImportException.class)
                .hasMessageContaining("not allowed");
    }
}
