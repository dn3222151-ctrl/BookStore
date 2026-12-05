package com.example.bookstore;

import com.example.bookstore.Entity.Books;
import com.example.bookstore.Repository.BooksRepository;
import com.example.bookstore.Repository.CategoriesRepository;
import com.example.bookstore.Repository.OrdersRepository;
import com.example.bookstore.Repository.UserRepository;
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
        Process browserTest = null;
        Path log = temp.resolve("browser.log");
        try {
            browserTest = new ProcessBuilder("node", "src/test/resources/customer-order-browser.cjs",
                    System.getProperty("bookstore.browser.chrome"), temp.toString(), String.valueOf(port),
                    String.valueOf(bookId), username).redirectErrorStream(true).redirectOutput(log.toFile()).start();
            assertTrue(browserTest.waitFor(60, TimeUnit.SECONDS), "Chrome E2E timed out");
            assertEquals(0, browserTest.exitValue(), () -> readLog(log));
            System.out.println(readLog(log));
            var buyer = users.findByUsername(username).orElseThrow();
            var history = orders.findByUserIdOrderByOrderDateDesc(buyer.getId());
            assertEquals(1, history.size());
            assertEquals("CANCELLED", history.get(0).getStatus());
            assertEquals(0, history.get(0).getTotalAmountDecimal().compareTo(new java.math.BigDecimal("980000.00")));
            assertEquals(100, books.findById(bookId).orElseThrow().getQuantity());
        } finally {
            if (browserTest != null && browserTest.isAlive()) {
                browserTest.descendants().forEach(ProcessHandle::destroyForcibly);
                browserTest.destroyForcibly();
                browserTest.waitFor(5, TimeUnit.SECONDS);
            }
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                users.findByUsername(username).ifPresent(buyer -> {
                    orders.findByUserIdOrderByOrderDateDesc(buyer.getId()).forEach(orders::delete);
                    orders.flush();
                    jdbc.update("delete from login_history where user_id = ?", buyer.getId());
                    users.delete(buyer);
                });
                books.deleteById(bookId);
            });
        }
    }

    private String readLog(Path log) {
        try {
            return Files.readString(log);
        } catch (java.io.IOException e) {
            return e.getMessage();
        }
    }
}
