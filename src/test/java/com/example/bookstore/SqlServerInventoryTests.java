package com.example.bookstore;

import com.example.bookstore.Entity.Books;
import com.example.bookstore.Entity.Orders;
import com.example.bookstore.Repository.BooksRepository;
import com.example.bookstore.Repository.CategoriesRepository;
import com.example.bookstore.Repository.OrdersRepository;
import com.example.bookstore.Repository.UserRepository;
import com.example.bookstore.Service.Impl.OrdersServiceImpl;
import com.example.bookstore.Service.OrderRejectedException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=none", "spring.jpa.show-sql=false", "spring.sql.init.mode=never"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(OrdersServiceImpl.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@EnabledIfSystemProperty(named = "bookstore.sql.inventory", matches = "true")
class SqlServerInventoryTests {
    @Autowired BooksRepository books;
    @Autowired CategoriesRepository categories;
    @Autowired UserRepository users;
    @Autowired OrdersRepository orders;
    @Autowired OrdersServiceImpl service;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void concurrentCheckoutAndCancellationUseRealDatabaseLocks() throws Exception {
        var category = categories.findAll().stream().findFirst().orElseThrow();
        int buyer = users.findAll().stream().findFirst().orElseThrow().getId();
        String marker = "QA tồn kho " + UUID.randomUUID();
        Books fixture = new Books();
        fixture.setTitle(marker);
        fixture.setPrice(75_000);
        fixture.setQuantity(1);
        fixture.setCategories(category);
        int bookId = books.saveAndFlush(fixture).getId();
        var executor = Executors.newFixedThreadPool(2);
        try {
            var transaction = new TransactionTemplate(transactionManager);
            assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
                service.createOrder(buyer, marker, Map.of(bookId, 1));
                throw new IllegalStateException("Kiểm tra rollback sau khi ghi đơn.");
            }));
            assertEquals(1, books.findById(bookId).orElseThrow().getQuantity());
            assertTrue(orders.findByUserIdOrderByOrderDateDesc(buyer).stream()
                    .noneMatch(order -> marker.equals(order.getShippingAddress())));

            var start = new CountDownLatch(1);
            Callable<Orders> purchase = () -> {
                start.await();
                try {
                    return service.createOrder(buyer, marker, Map.of(bookId, 1));
                } catch (OrderRejectedException e) {
                    assertTrue(e.getMessage().contains("chỉ còn 0 cuốn"), e.getMessage());
                    return null;
                }
            };
            var first = executor.submit(purchase);
            var second = executor.submit(purchase);
            start.countDown();
            Orders a = first.get(25, TimeUnit.SECONDS);
            Orders b = second.get(25, TimeUnit.SECONDS);
            assertTrue((a == null) ^ (b == null));
            int orderId = (a == null ? b : a).getId();
            assertEquals(0, books.findById(bookId).orElseThrow().getQuantity());
            assertEquals(75_000, orders.findById(orderId).orElseThrow().getTotalAmount());
            var cancelA = executor.submit(() -> service.cancelOrder(orderId));
            var cancelB = executor.submit(() -> service.updateOrderStatus(orderId, "CANCELLED"));
            cancelA.get(25, TimeUnit.SECONDS);
            cancelB.get(25, TimeUnit.SECONDS);
            assertEquals("CANCELLED", orders.findById(orderId).orElseThrow().getStatus());
            assertEquals(1, books.findById(bookId).orElseThrow().getQuantity());
        } finally {
            executor.shutdownNow();
            executor.awaitTermination(30, TimeUnit.SECONDS);
            orders.findByUserIdOrderByOrderDateDesc(buyer).stream()
                    .filter(order -> marker.equals(order.getShippingAddress()))
                    .forEach(order -> orders.deleteById(order.getId()));
            books.deleteById(bookId);
        }
    }
}
