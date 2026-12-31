package com.proxai.provider;

import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The part "providers" of application.yml. The order of the list is the order in which we ask them. */
@ConfigurationProperties("providers")
public record ProviderSettings(int timeoutSeconds, List<Provider> list) {

    /** The models translate our names, such as "small", into the names this provider uses. */
    public record Provider(String name, String format, String url, String key, String limitField,
                           Map<String, String> models) {
    }
}
