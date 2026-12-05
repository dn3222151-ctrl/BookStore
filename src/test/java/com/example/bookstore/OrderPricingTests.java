package com.example.bookstore;

import com.example.bookstore.Entity.Books;
import com.example.bookstore.Response.CartItem;
import com.example.bookstore.Service.CultivationHelper;
import com.example.bookstore.Service.OrderPricing;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrderPricingTests {
    @Test
    void appliesAllAutomaticAndManualRealmRates() {
        int[] points = {0, 20, 60, 150, 300, 500, 800, 1200, 2000};
        int[] rates = {0, 2, 5, 8, 12, 15, 18, 20, 25};
        for (int level = 0; level < rates.length; level++) {
            var automatic = CultivationHelper.calculateRealm(points[level] * 10_000d, 0);
            var assigned = CultivationHelper.calculateRealm(0, 0, CultivationHelper.REALMS[level]);
            for (var realm : List.of(automatic, assigned)) {
                assertEquals(level, realm.level);
                assertEquals(rates[level], realm.discountPercent);
                var quote = OrderPricing.quote(List.of(item(1, 245_000, 1)), realm.name, realm.discountPercent);
                assertMoney(245_000 - 2_450 * rates[level], quote.finalAmount());
                assertMoney(2_450 * rates[level], quote.discountAmount());
                assertMoney(0, quote.shippingFee());
            }
        }
    }

    @Test
    void roundsOnceOnCombinedSubtotalAndKeepsCents() {
        var quote = OrderPricing.quote(List.of(item(1, 9.20, 25), item(2, 1.20, 1)), "Trúc Cơ Kỳ", 5);
        assertEquals(0, new BigDecimal("231.20").compareTo(quote.subtotal()));
        assertMoney(12, quote.discountAmount());
        assertEquals(0, new BigDecimal("219.20").compareTo(quote.finalAmount()));
        var auditCase = OrderPricing.quote(List.of(item(1, 9.20, 25)), "Trúc Cơ Kỳ", 5);
        assertMoney(218, auditCase.finalAmount());
    }

    private static CartItem item(int id, double price, int quantity) {
        var book = new Books();
        book.setPrice(price);
        book.setQuantity(quantity);
        return new CartItem(id, book, quantity);
    }

    private static void assertMoney(int expected, BigDecimal actual) {
        assertEquals(0, BigDecimal.valueOf(expected).compareTo(actual));
    }
}
