package com.proxai.common;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** Clients for other programs. The time limit keeps a slow program from blocking us forever. */
public class Http {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);

    /** For providers. The time limit counts from one piece of an answer to the next, so a long answer may take longer. */
    public static RestClient streamingClient(String url, int timeoutSeconds) {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        return RestClient.builder().baseUrl(url).requestFactory(requestFactory).build();
    }

    /** For many short calls. The other client loses about 15 ms before each call on Windows. */
    public static RestClient quickClient(String url, int timeoutSeconds) {
        // Without the version, it would ask for HTTP/2 first, which our AI service does not speak.
        var http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(CONNECT_TIMEOUT).build();
        var requestFactory = new JdkClientHttpRequestFactory(http);
        requestFactory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
        return RestClient.builder().baseUrl(url).requestFactory(requestFactory).build();
    }
}
