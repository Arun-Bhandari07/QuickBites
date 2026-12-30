package com.quickbites.pricing;

import java.math.BigDecimal;
import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("quickbites.pricing")
public record Pricing(@NotNull @PositiveOrZero @Digits(integer=10,fraction=2) BigDecimal deliveryFee,
                      @NotNull @Positive BigDecimal freeAbove) {
    public record Quote(BigDecimal subtotal, BigDecimal deliveryFee, BigDecimal total, String currency) {
        public String etag() {
            return "\"" + currency + "-" + subtotal.setScale(2).toPlainString() + "-" + deliveryFee.setScale(2).toPlainString() + "\"";
        }
    }

    public Quote quote(BigDecimal subtotal) {
        BigDecimal fee = subtotal.compareTo(freeAbove) > 0 ? BigDecimal.ZERO : deliveryFee;
        return new Quote(subtotal, fee, subtotal.add(fee), "NPR");
    }
}
