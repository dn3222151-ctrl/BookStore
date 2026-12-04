package com.example.bookstore;

import com.example.bookstore.Request.BookRequest;
import com.example.bookstore.Request.CustomerForms;
import com.example.bookstore.Request.FormRules;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;

class InputValidationTests {
    @Test
    void rejectsInvalidShippingFieldsAndAcceptsVietnameseMobileNumbers() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var input = new CustomerForms.Checkout();
            input.setFullName("123");
            input.setPhone("09123ABC78");
            input.setAddress("   ");
            assertEquals(3, validator.validate(input).size());
            input.setFullName("Nguyễn Thị Ánh");
            input.setPhone("+84912345678");
            input.setAddress("12 Nguyễn Trãi");
            assertTrue(validator.validate(input).isEmpty());
        }
    }

    @Test
    void rejectsInvalidBookFieldsAndUrls() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var book = new BookRequest();
            book.setTitle("   ");
            book.setPrice(new BigDecimal("100000000.123"));
            book.setQuantity(-1);
            assertEquals(4, validator.validate(book).size());
            assertFalse(FormRules.safeImageUrl("javascript:void(0)"));
            assertFalse(FormRules.safeImageUrl("https://user:pass@example.org/cover.png"));
            assertTrue(FormRules.safeImageUrl("https://example.org/cover.png"));
        }
    }
}
