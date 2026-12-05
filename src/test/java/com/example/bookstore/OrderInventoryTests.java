package com.example.bookstore;

import com.example.bookstore.Entity.Books;
import com.example.bookstore.Entity.Orders;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Repository.BooksRepository;
import com.example.bookstore.Repository.OrdersRepository;
import com.example.bookstore.Repository.UserRepository;
import com.example.bookstore.Service.Impl.OrdersServiceImpl;
import com.example.bookstore.Service.OrderRejectedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.Map;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderInventoryTests {
    @Mock BooksRepository books;
    @Mock OrdersRepository orders;
    @Mock UserRepository users;
    @InjectMocks OrdersServiceImpl service;

    @Test
    void rejectsEntireCartWhenOneBookIsMissingOrShort() {
        authenticateBuyer();
        Books first = book(1, 5);
        Books last = book(2, 1);
        when(books.findForUpdate(1)).thenReturn(Optional.of(first));
        when(books.findForUpdate(2)).thenReturn(Optional.of(last), Optional.empty());
        assertThrows(OrderRejectedException.class, () -> service.createOrder(3, "Địa chỉ", Map.of(1, 2, 2, 3)));
        assertThrows(OrderRejectedException.class, () -> service.createOrder(3, "Địa chỉ", Map.of(1, 2, 2, 1)));
        assertEquals(5, first.getQuantity());
        assertEquals(1, last.getQuantity());
        verifyNoInteractions(orders);
    }

    @Test
    void checkoutAndBothCancellationPathsChangeStockExactlyOnce() {
        authenticateBuyer();
        Books title = book(1, 1);
        when(books.findForUpdate(1)).thenReturn(Optional.of(title));
        when(orders.saveAndFlush(any(Orders.class))).thenAnswer(call -> call.getArgument(0));
        Orders order = service.createOrder(3, "Địa chỉ", Map.of(1, 1), 10);
        assertEquals(0, title.getQuantity());
        assertEquals(67_500, order.getTotalAmount());
        assertThrows(OrderRejectedException.class, () -> service.createOrder(3, "Địa chỉ", Map.of(1, 1)));
        when(orders.findForUpdate(9)).thenReturn(Optional.of(order));
        service.updateOrderStatus(9, "CANCELLED");
        service.cancelOrder(9);
        assertEquals(1, title.getQuantity());
        assertEquals("CANCELLED", order.getStatus());
        assertThrows(OrderRejectedException.class, () -> service.updateOrderStatus(9, "CONFIRMED"));
    }

    @Test
    void refusesToCreateAnyNewOrderWithoutAnOwner() {
        assertThrows(OrderRejectedException.class, () -> service.createOrder(null, "Địa chỉ", Map.of(1, 1)));
        assertThrows(OrderRejectedException.class, () -> service.confirmOrder(null, "Địa chỉ", Map.of(1, 1), null));
        verifyNoInteractions(books, orders, users);
    }

    private void authenticateBuyer() {
        User buyer = new User();
        buyer.setId(3);
        when(users.findById(3)).thenReturn(Optional.of(buyer));
    }

    private Books book(int id, int stock) {
        Books book = new Books();
        book.setId(id);
        book.setTitle("Sách " + id);
        book.setQuantity(stock);
        book.setPrice(75_000);
        return book;
    }
}
