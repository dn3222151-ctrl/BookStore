package com.example.bookstore.Service;

import com.example.bookstore.Response.CartItem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;

public final class OrderPricing {
    private OrderPricing() {}

    public record Line(int bookId, int quantity, int stock, BigDecimal unitPrice) {}

    public record Quote(List<Line> lines, String realmName, int discountPercent, BigDecimal subtotal,
                        BigDecimal discountAmount, BigDecimal shippingFee, BigDecimal finalAmount) {
        public String discountNote() {
            return discountPercent > 0 && realmName != null
                    ? " [Ưu đãi " + realmName + " -" + discountPercent + "%]" : "";
        }
    }

    public static Quote quote(List<CartItem> items, String realmName, int discountPercent) {
        List<Line> lines = items.stream()
                .map(item -> new Line(item.getBookId(), item.getQuantity(), item.getStock(), item.getUnitPrice()))
                .sorted(Comparator.comparingInt(Line::bookId))
                .toList();
        BigDecimal subtotal = items.stream().map(CartItem::getSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal discount = subtotal.multiply(BigDecimal.valueOf(discountPercent))
                .movePointLeft(2).setScale(0, RoundingMode.HALF_UP).min(subtotal);
        // BookStore currently ships without charging a fee.
        BigDecimal shippingFee = BigDecimal.ZERO;
        return new Quote(lines, realmName, discountPercent, subtotal, discount, shippingFee,
                subtotal.subtract(discount).add(shippingFee));
    }
}
