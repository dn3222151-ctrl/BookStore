package com.example.bookstore;

import com.example.bookstore.Entity.Books;
import com.example.bookstore.Entity.Categories;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Repository.BooksRepository;
import com.example.bookstore.Repository.CategoriesRepository;
import com.example.bookstore.Repository.OrdersRepository;
import com.example.bookstore.Repository.UserRepository;
import com.example.bookstore.Service.CultivationHelper;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.jpa.hibernate.ddl-auto=none", "spring.sql.init.mode=never", "spring.jpa.show-sql=false"})
class BookStoreApplicationTests {

    @MockitoBean DataInitializer dataInitializer;
    @Autowired BooksRepository books;
    @Autowired CategoriesRepository categories;
    @Autowired OrdersRepository orders;
    @Autowired UserRepository users;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactionManager;
    @LocalServerPort int port;

    @Test
    void contextLoads() {
    }

    @Test
    @EnabledIfSystemProperty(named = "bookstore.browser.chrome", matches = ".+")
    void browserCheckoutRegistrationAndCancellation(@TempDir Path temp) throws Exception {
        String username = "qa_" + UUID.randomUUID().toString().replace("-", "");
        var fixture = new Books();
        fixture.setTitle(username);
        fixture.setPrice(245000);
        fixture.setQuantity(100);
        fixture.setCategories(categories.findAll().stream().findFirst().orElseThrow());
        int bookId = books.saveAndFlush(fixture).getId();
        try {
            runBrowser(temp, bookId, username, "");
            var buyer = users.findByUsername(username).orElseThrow();
            var history = orders.findByUserIdOrderByOrderDateDesc(buyer.getId());
            assertEquals(1, history.size());
            assertEquals("CANCELLED", history.get(0).getStatus());
            assertEquals(0, history.get(0).getTotalAmountDecimal().compareTo(new BigDecimal("980000.00")));
            assertEquals(100, books.findById(bookId).orElseThrow().getQuantity());
        } finally {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                users.findByUsername(username).ifPresent(this::deleteBrowserBuyer);
                books.deleteById(bookId);
            });
        }
    }

    @Test
    @EnabledIfSystemProperty(named = "bookstore.browser.chrome", matches = ".+")
    void browserCatalogDiscountAndCheckoutShareTheSameQuote(@TempDir Path temp) throws Exception {
        String username = "qa_" + UUID.randomUUID().toString().replace("-", "");
        var tx = new TransactionTemplate(transactionManager);
        int[] ids = tx.execute(status -> {
            var category = new Categories();
            category.setName(username);
            categories.saveAndFlush(category);
            var buyer = new User();
            buyer.setUsername(username);
            buyer.setPassword("temporary_qa_password");
            buyer.setEmail(username + "@example.test");
            buyer.setFullName("Khách Kiểm Thử");
            buyer.setRole("USER");
            buyer.setCustomRealm(CultivationHelper.REALMS[8]);
            users.saveAndFlush(buyer);
            return new int[]{category.getId(), buyer.getId(), saveBrowserBook(category, username, 245000),
                    saveBrowserBook(category, username + "_related", 9.20)};
        });
        try {
            runBrowser(temp, ids[2], username, String.valueOf(ids[3]));
            tx.executeWithoutResult(status -> {
                var history = orders.findByUserIdOrderByOrderDateDesc(ids[1]);
                assertEquals(1, history.size());
                var order = history.get(0);
                assertEquals(new BigDecimal("183750.00"), order.getTotalAmountDecimal());
                assertEquals(245000, order.getOrderDetails().get(0).getPrice());
                assertEquals(245000, books.findById(ids[2]).orElseThrow().getPrice());
                assertEquals(99, books.findById(ids[2]).orElseThrow().getQuantity());
            });
        } finally {
            tx.executeWithoutResult(status -> {
                users.findById(ids[1]).ifPresent(this::deleteBrowserBuyer);
                books.deleteById(ids[2]);
                books.deleteById(ids[3]);
                books.flush();
                categories.deleteById(ids[0]);
            });
        }
    }

    private int saveBrowserBook(Categories category, String title, double price) {
        var book = new Books();
        book.setCategories(category);
        book.setTitle(title);
        book.setPrice(price);
        book.setQuantity(100);
        return books.saveAndFlush(book).getId();
    }

    private void runBrowser(Path temp, int bookId, String username, String relatedId) throws Exception {
        Path log = temp.resolve("browser.log");
        Process browserTest = new ProcessBuilder("node", "src/test/resources/customer-order-browser.cjs",
                System.getProperty("bookstore.browser.chrome"), temp.toString(), String.valueOf(port),
                String.valueOf(bookId), username, relatedId).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        try {
            assertTrue(browserTest.waitFor(60, TimeUnit.SECONDS), () -> readLog(log));
            assertEquals(0, browserTest.exitValue(), () -> readLog(log));
            System.out.println(readLog(log));
        } finally {
            if (browserTest.isAlive()) {
                browserTest.descendants().forEach(ProcessHandle::destroyForcibly);
                browserTest.destroyForcibly();
                browserTest.waitFor(5, TimeUnit.SECONDS);
            }
        }
    }

    private void deleteBrowserBuyer(User buyer) {
        orders.findByUserIdOrderByOrderDateDesc(buyer.getId()).forEach(orders::delete);
        orders.flush();
        jdbc.update("delete from view_history where user_id = ?", buyer.getId());
        jdbc.update("delete from login_history where user_id = ?", buyer.getId());
        users.delete(buyer);
    }

    private String readLog(Path log) {
        try {
            return Files.readString(log);
        } catch (java.io.IOException e) {
            return e.getMessage();
        }
    }
}
