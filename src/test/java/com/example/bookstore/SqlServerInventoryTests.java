package com.example.bookstore;

import com.example.bookstore.Entity.Books;
import com.example.bookstore.Entity.Orders;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Response.CartItem;
import com.example.bookstore.Service.CultivationHelper;
import com.example.bookstore.Service.OrderPricing;
import java.math.BigDecimal;
import com.example.bookstore.Repository.BooksRepository;
import com.example.bookstore.Repository.CategoriesRepository;
import com.example.bookstore.Repository.OrdersRepository;
import com.example.bookstore.Repository.UserRepository;
import com.example.bookstore.Service.Impl.OrdersServiceImpl;
import com.example.bookstore.Service.OrderRejectedException;
import com.example.bookstore.Controller.OrdersController;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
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
    @Transactional(readOnly = true)
    void searchesExistingOrdersByIdAndCustomerNameWithStatus() {
        Orders sample = orders.findAllByOrderByOrderDateDesc().stream()
                .filter(order -> order.getUser() != null && order.getUser().getFullName() != null
                        && !order.getUser().getFullName().isBlank() && order.getStatus() != null)
                .findFirst().orElseThrow();
        int id = sample.getId();
        String name = sample.getUser().getFullName().strip();
        String differentStatus = "COMPLETED".equalsIgnoreCase(sample.getStatus()) ? "PENDING" : "COMPLETED";

        assertTrue(service.searchOrders(String.valueOf(id), "ALL").stream().anyMatch(order -> order.getId() == id));
        var byCustomer = service.searchOrders(" " + name.toUpperCase(java.util.Locale.ROOT) + " ", sample.getStatus());
        assertTrue(byCustomer.stream().anyMatch(order -> order.getId() == id));
        assertTrue(byCustomer.stream().allMatch(order -> sample.getStatus().equalsIgnoreCase(order.getStatus())));
        assertTrue(service.searchOrders(name, differentStatus).stream().noneMatch(order -> order.getId() == id));
        assertTrue(service.searchOrders("%", "ALL").stream().allMatch(order ->
                order.getUser() != null && order.getUser().getFullName() != null && order.getUser().getFullName().contains("%")));
    }

    @Test
    void confirmsLatestQuoteAndKeepsHistoricalTotalInSqlServer() {
        var book = new Books();
        String marker = UUID.randomUUID().toString().replace("-", "");
        book.setTitle("QA báo giá " + marker);
        book.setCategories(categories.findAll().stream().findFirst().orElseThrow());
        book.setPrice(245_000);
        book.setQuantity(3);
        var user = new User();
        user.setUsername("qa_" + marker);
        user.setEmail("qa_" + marker + "@example.test");
        user.setFullName("Khách kiểm thử");
        user.setRole("USER");
        user.setPassword(marker);
        user.setCustomRealm(CultivationHelper.REALMS[2]);
        var tx = new TransactionTemplate(transactionManager);
        int[] ids = tx.execute(status -> new int[]{books.saveAndFlush(book).getId(), users.saveAndFlush(user).getId()});
        int bookId = ids[0], userId = ids[1];
        try {
            var cart = Map.of(bookId, 1);
            var items = java.util.List.of(new CartItem(bookId, book, 1));
            var oldQuote = OrderPricing.quote(items, CultivationHelper.REALMS[2], 5);
            tx.executeWithoutResult(status -> users.findById(userId).orElseThrow().setCustomRealm(CultivationHelper.REALMS[8]));
            assertThrows(OrderRejectedException.class, () -> service.confirmOrder(userId, "Địa chỉ QA", cart, oldQuote));
            assertEquals(3, books.findById(bookId).orElseThrow().getQuantity());
            assertTrue(orders.findByUserIdOrderByOrderDateDesc(userId).isEmpty());

            var newQuote = OrderPricing.quote(items, CultivationHelper.REALMS[8], 25);
            var order = service.confirmOrder(userId, "Địa chỉ QA", cart, newQuote);
            assertEquals(new BigDecimal("183750.00"), orders.findById(order.getId()).orElseThrow().getTotalAmountDecimal());
            tx.executeWithoutResult(status -> {
                books.findById(bookId).orElseThrow().setPrice(390_000);
                users.findById(userId).orElseThrow().setCustomRealm(null);
            });
            tx.executeWithoutResult(status -> {
                var saved = orders.findById(order.getId()).orElseThrow();
                assertEquals(new BigDecimal("183750.00"), saved.getTotalAmountDecimal());
                assertEquals(245_000, saved.getOrderDetails().get(0).getPrice());
                assertEquals(2, books.findById(bookId).orElseThrow().getQuantity());
            });
            tx.executeWithoutResult(status -> {
                var updated = books.findById(bookId).orElseThrow();
                updated.setPrice(9.20);
                updated.setQuantity(25);
                users.findById(userId).orElseThrow().setCustomRealm(CultivationHelper.REALMS[2]);
            });
            var decimalQuote = OrderPricing.quote(java.util.List.of(new CartItem(bookId,
                    books.findById(bookId).orElseThrow(), 25)), CultivationHelper.REALMS[2], 5);
            var decimalOrder = service.confirmOrder(userId, "Địa chỉ QA", Map.of(bookId, 25), decimalQuote);
            assertEquals(new BigDecimal("218.00"), orders.findById(decimalOrder.getId()).orElseThrow().getTotalAmountDecimal());
        } finally {
            tx.executeWithoutResult(status -> orders.findByUserIdOrderByOrderDateDesc(userId).forEach(orders::delete));
            books.deleteById(bookId);
            users.deleteById(userId);
        }
    }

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

    @Test
    void customerCancellationPreservesHistoryAndRollsBackAllStockOnOverflow() {
        withCancellationFixture((tx, buyer, first, second, marker) -> {
            tx.executeWithoutResult(status -> users.findById(buyer).orElseThrow().setCustomRealm(CultivationHelper.REALMS[8]));
            var cart = Map.of(first, 4, second, 3);
            var quote = OrderPricing.quote(java.util.List.of(
                    new CartItem(first, books.findById(first).orElseThrow(), 4),
                    new CartItem(second, books.findById(second).orElseThrow(), 3)), CultivationHelper.REALMS[8], 25);
            var pending = service.confirmOrder(buyer, marker, cart, quote);
            assertEquals(96, stock(first));
            assertEquals(47, stock(second));
            assertThrows(OrderRejectedException.class, () -> service.cancelCustomerOrder(pending.getId(), -1));
            assertThrows(OrderRejectedException.class, () -> service.cancelCustomerOrder(-1, buyer));
            assertNull(service.getCustomerOrder(pending.getId(), -1));
            assertNotNull(service.getCustomerOrder(pending.getId(), buyer));

            tx.executeWithoutResult(status -> books.findById(second).orElseThrow().setQuantity(Integer.MAX_VALUE));
            assertThrows(OrderRejectedException.class, () -> service.cancelCustomerOrder(pending.getId(), buyer));
            assertEquals(96, stock(first));
            assertEquals(Integer.MAX_VALUE, stock(second));
            assertEquals("PENDING", orders.findById(pending.getId()).orElseThrow().getStatus());
            tx.executeWithoutResult(status -> books.findById(second).orElseThrow().setQuantity(47));

            tx.executeWithoutResult(status -> users.findById(buyer).orElseThrow().setCustomRealm(null));
            int before = tx.execute(status -> currentDiscount(buyer));
            assertTrue(before > 0);
            service.cancelCustomerOrder(pending.getId(), buyer);
            assertEquals(100, stock(first));
            assertEquals(50, stock(second));
            assertThrows(OrderRejectedException.class, () -> service.cancelCustomerOrder(pending.getId(), buyer));
            assertEquals(100, stock(first));
            assertEquals(50, stock(second));
            tx.executeWithoutResult(status -> {
                var history = service.getOrdersByUserId(buyer);
                assertEquals(1, history.size());
                var cancelled = history.get(0);
                assertEquals("CANCELLED", cancelled.getStatus());
                assertEquals(0, pending.getTotalAmountDecimal().compareTo(cancelled.getTotalAmountDecimal()));
                assertEquals(pending.getShippingAddress(), cancelled.getShippingAddress());
                assertTrue(cancelled.getShippingAddress().contains("25%"));
                assertEquals(Map.of(first, 4, second, 3), cancelled.getOrderDetails().stream()
                        .collect(java.util.stream.Collectors.toMap(d -> d.getBook().getId(), d -> d.getQuantity())));
                assertTrue(cancelled.getOrderDetails().stream().allMatch(d -> d.getPrice() == 245_000));
                assertEquals(0, currentDiscount(buyer));
                users.findById(buyer).orElseThrow().setCustomRealm(CultivationHelper.REALMS[8]);
            });

            var confirmed = service.createOrder(buyer, marker, Map.of(first, 1));
            service.updateOrderStatus(confirmed.getId(), "CONFIRMED");
            service.cancelCustomerOrder(confirmed.getId(), buyer);
            assertEquals(100, stock(first));
            assertEquals(25, tx.execute(status -> currentDiscount(buyer)).intValue());

            var delivered = service.createOrder(buyer, marker, Map.of(first, 1));
            service.updateOrderStatus(delivered.getId(), "CONFIRMED");
            service.updateOrderStatus(delivered.getId(), "SHIPPING");
            assertThrows(OrderRejectedException.class, () -> service.cancelCustomerOrder(delivered.getId(), buyer));
            service.updateOrderStatus(delivered.getId(), "COMPLETED");
            assertThrows(OrderRejectedException.class, () -> service.cancelCustomerOrder(delivered.getId(), buyer));
            assertEquals(99, stock(first));

            var admin = new User();
            admin.setRole("ADMIN");
            var adminSession = new MockHttpSession();
            adminSession.setAttribute("currentUser", admin);
            var model = new ExtendedModelMap();
            var controller = new OrdersController();
            ReflectionTestUtils.setField(controller, "ordersService", service);
            controller.listOrders("CANCELLED", null, model, adminSession);
            assertEquals(0.0, model.get("totalRevenue"));
            controller.listOrders("ALL", String.valueOf(delivered.getId()), model, adminSession);
            var displayed = service.searchOrders(String.valueOf(delivered.getId()), "ALL");
            assertEquals(displayed.stream().filter(o -> "COMPLETED".equals(o.getStatus())).mapToDouble(Orders::getTotalAmount).sum(),
                    model.get("totalRevenue"));
        });
    }

    @Test
    void customerCancelRacesWithRepeatAdminCancelAndShippingOnSqlServer() {
        withCancellationFixture((tx, buyer, first, second, marker) -> {
            var pending = service.createOrder(buyer, marker, Map.of(first, 4));
            race(() -> service.cancelCustomerOrder(pending.getId(), buyer),
                    () -> service.cancelCustomerOrder(pending.getId(), buyer));
            assertEquals("CANCELLED", orders.findById(pending.getId()).orElseThrow().getStatus());
            assertEquals(100, stock(first));

            var adminRace = service.createOrder(buyer, marker, Map.of(first, 4));
            race(() -> service.cancelCustomerOrder(adminRace.getId(), buyer),
                    () -> service.cancelOrder(adminRace.getId()));
            assertEquals("CANCELLED", orders.findById(adminRace.getId()).orElseThrow().getStatus());
            assertEquals(100, stock(first));

            var shippingRace = service.createOrder(buyer, marker, Map.of(first, 4));
            service.updateOrderStatus(shippingRace.getId(), "CONFIRMED");
            race(() -> service.cancelCustomerOrder(shippingRace.getId(), buyer),
                    () -> service.updateOrderStatus(shippingRace.getId(), "SHIPPING"));
            String result = orders.findById(shippingRace.getId()).orElseThrow().getStatus();
            assertTrue("CANCELLED".equals(result) || "SHIPPING".equals(result));
            assertEquals("CANCELLED".equals(result) ? 100 : 96, stock(first));
        });
    }

    private int stock(int bookId) {
        return books.findById(bookId).orElseThrow().getQuantity();
    }

    private int currentDiscount(int buyer) {
        return CultivationHelper.calculateForUser(users.findById(buyer).orElseThrow(),
                service.getOrdersByUserId(buyer)).discountPercent;
    }

    private void race(Runnable first, Runnable second) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        try {
            var ready = new CountDownLatch(2);
            var start = new CountDownLatch(1);
            var left = pool.submit(attempt(first, ready, start));
            var right = pool.submit(attempt(second, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            String leftError = left.get(25, TimeUnit.SECONDS);
            String rightError = right.get(25, TimeUnit.SECONDS);
            assertTrue(leftError == null || rightError == null);
            for (String error : new String[]{leftError, rightError}) {
                if (error != null) assertTrue(error.contains("đã được hủy") || error.contains("đang giao")
                        || error.contains("Không thể chuyển"), error);
            }
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(30, TimeUnit.SECONDS);
        }
    }

    private Callable<String> attempt(Runnable action, CountDownLatch ready, CountDownLatch start) {
        return () -> {
            ready.countDown();
            start.await();
            try {
                action.run();
                return null;
            } catch (OrderRejectedException e) {
                return e.getMessage();
            }
        };
    }

    private void withCancellationFixture(CancellationCase scenario) {
        var tx = new TransactionTemplate(transactionManager);
        String marker = "qa_" + UUID.randomUUID().toString().replace("-", "");
        int[] ids = tx.execute(status -> {
            var category = categories.findAll().stream().findFirst().orElseThrow();
            var user = new User();
            user.setUsername(marker);
            user.setEmail(marker + "@example.test");
            user.setFullName("Khách kiểm thử " + marker);
            user.setRole("USER");
            user.setPassword(marker);
            int[] fixture = {users.saveAndFlush(user).getId(), 0, 0};
            for (int i = 1; i < fixture.length; i++) {
                var book = new Books();
                book.setTitle(marker + "_" + i);
                book.setPrice(245_000);
                book.setQuantity(i == 1 ? 100 : 50);
                book.setCategories(category);
                fixture[i] = books.saveAndFlush(book).getId();
            }
            return fixture;
        });
        try {
            scenario.run(tx, ids[0], ids[1], ids[2], marker);
        } catch (Exception e) {
            throw new AssertionError(e);
        } finally {
            tx.executeWithoutResult(status -> {
                orders.findByUserIdOrderByOrderDateDesc(ids[0]).forEach(orders::delete);
                orders.flush();
                books.deleteById(ids[1]);
                books.deleteById(ids[2]);
                users.deleteById(ids[0]);
            });
        }
    }

    @FunctionalInterface
    private interface CancellationCase {
        void run(TransactionTemplate tx, int buyer, int firstBook, int secondBook, String marker) throws Exception;
    }
}
