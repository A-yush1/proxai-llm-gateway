package com.proxai.usage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.proxai.chat.ChatResponse.Usage;

class PriceListTest {

    private final PriceList prices = new PriceList(
            Map.of("small", new PriceList.Price(new BigDecimal("0.50"), new BigDecimal("1.50"))));

    @Test
    void addsInputAndOutputCost() {
        // 1,000 × $0.50 + 500 × $1.50, per million = $0.0005 + $0.00075
        BigDecimal cost = prices.cost("small", new Usage(1000, 500, 1500));

        assertEquals(0, new BigDecimal("0.00125").compareTo(cost));
    }

    @Test
    void saysNothingAboutAModelItDoesNotKnow() {
        assertNull(prices.cost("unknown", new Usage(1000, 500, 1500)));
    }
}
