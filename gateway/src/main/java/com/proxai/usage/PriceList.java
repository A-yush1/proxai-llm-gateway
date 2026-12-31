package com.proxai.usage;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.proxai.chat.ChatResponse.Usage;

/** The prices in application.yml, in US dollars per million tokens. */
@ConfigurationProperties("price-list")
public record PriceList(Map<String, Price> models) {

    public record Price(BigDecimal input, BigDecimal output) {
    }

    /** Returns null when we do not know the price, because 0 would claim that the call was free. */
    public BigDecimal cost(String model, Usage usage) {
        Price price = models.get(model);
        if (price == null) {
            return null;
        }
        BigDecimal input = price.input().multiply(BigDecimal.valueOf(usage.promptTokens()));
        BigDecimal output = price.output().multiply(BigDecimal.valueOf(usage.completionTokens()));
        return input.add(output).movePointLeft(6);
    }
}
