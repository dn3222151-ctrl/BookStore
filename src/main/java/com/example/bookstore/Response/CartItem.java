package com.example.bookstore.Response;

import com.example.bookstore.Entity.Books;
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
        return book != null && quantity > 0 && quantity <= book.getQuantity() && book.getPrice() > 0;
    }

    public int getStock() {
        return book == null ? 0 : book.getQuantity();
    }

    public double getSubtotal() {
        return book != null ? book.getPrice() * quantity : 0.0;
    }
}

