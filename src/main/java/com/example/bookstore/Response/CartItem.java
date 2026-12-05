package com.example.bookstore.Response;

import com.example.bookstore.Entity.Books;
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class CartItem {
    private int bookId;
    private Books book;
    private int quantity;

    public boolean isAvailable() {
        return book != null && quantity > 0 && quantity <= book.getQuantity() && getUnitPrice().signum() > 0;
    }

    public int getStock() {
        return book == null ? 0 : book.getQuantity();
    }

    public BigDecimal getUnitPrice() {
        return book != null && Double.isFinite(book.getPrice()) && book.getPrice() > 0
                ? BigDecimal.valueOf(book.getPrice()) : BigDecimal.ZERO;
    }

    public BigDecimal getSubtotal() {
        return getUnitPrice().multiply(BigDecimal.valueOf(quantity));
    }
}

