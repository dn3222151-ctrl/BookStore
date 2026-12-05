package com.example.bookstore;

import com.example.bookstore.Controller.ShopController;
import com.example.bookstore.Entity.Books;
import com.example.bookstore.Entity.Categories;
import com.example.bookstore.Entity.ForumPost;
import com.example.bookstore.Entity.OrderDetails;
import com.example.bookstore.Entity.Orders;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Repository.ForumPostRepository;
import com.example.bookstore.Repository.OrdersRepository;
import com.example.bookstore.Repository.UserRepository;
import com.example.bookstore.Repository.ViewHistoryRepository;
import com.example.bookstore.Service.BooksService;
import com.example.bookstore.Service.CategoriesService;
import com.example.bookstore.Service.CultivationHelper;
import com.example.bookstore.Service.OrdersService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.StringTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ShopCatalogTests {
    @Test
    void rendersRankedBooksWithBackendPricesAndBookReviews() throws Exception {
        var category = new Categories();
        category.setId(5);
        category.setName("Văn học");
        var book = book(1, 245000, category);
        var related = book(2, 9.20, category);
        var buyer = new User();
        buyer.setId(7);
        buyer.setFullName("Khách kiểm thử");
        buyer.setCustomRealm(CultivationHelper.REALMS[8]);
        var review = new ForumPost();
        review.setUser(buyer);
        review.setBook(book);
        review.setRating(4);
        review.setContent("Sách hay & đáng đọc");
        review.setCreatedAt(LocalDateTime.of(2026, 12, 5, 12, 0));

        var controller = new ShopController();
        var books = mock(BooksService.class);
        var categories = mock(CategoriesService.class);
        var users = mock(UserRepository.class);
        var history = mock(ViewHistoryRepository.class);
        var orders = mock(OrdersRepository.class);
        var reviews = mock(ForumPostRepository.class);
        ReflectionTestUtils.setField(controller, "booksService", books);
        ReflectionTestUtils.setField(controller, "categoriesService", categories);
        ReflectionTestUtils.setField(controller, "userRepository", users);
        ReflectionTestUtils.setField(controller, "viewHistoryRepository", history);
        ReflectionTestUtils.setField(controller, "ordersRepository", orders);
        ReflectionTestUtils.setField(controller, "ordersService", mock(OrdersService.class));
        ReflectionTestUtils.setField(controller, "forumPostRepository", reviews);
        when(books.searchAndFilter(null, null)).thenReturn(List.of(related, book));
        when(books.getById(1)).thenReturn(book);
        when(books.getBooksByCategory(5)).thenReturn(List.of(book, related));
        when(categories.getAllCategories()).thenReturn(List.of(category));
        when(users.findById(7)).thenReturn(Optional.of(buyer));
        when(orders.findAll()).thenReturn(List.of(order(book, "COMPLETED", 2), order(related, "CANCELLED", 9)));
        when(reviews.findByBookIsNotNullAndRatingIsNotNullOrderByCreatedAtDesc()).thenReturn(List.of(review));
        when(reviews.findByBookIdAndRatingIsNotNullOrderByCreatedAtDesc(1)).thenReturn(List.of(review));

        var servlet = new MockServletContext();
        var request = new MockHttpServletRequest(servlet, "GET", "/shop");
        request.getSession().setAttribute("currentUser", buyer);
        var exchange = JakartaServletWebApplication.buildApplication(servlet)
                .buildExchange(request, new MockHttpServletResponse());
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(new StringTemplateResolver());

        var catalog = new ExtendedModelMap();
        assertEquals("Shop", controller.shopCatalog(null, null, catalog, request.getSession()));
        var ranking = (List<?>) catalog.get("bestSellerBooks");
        assertEquals(1, ((ShopController.BestSellerItem) ranking.get(0)).getId());
        assertEquals(0, ((ShopController.BestSellerItem) ranking.get(1)).getSoldCount());
        String shop = engine.process(Files.readString(Path.of("src/main/resources/templates/Shop.html")),
                new WebContext(exchange, Locale.ROOT, catalog));
        assertTrue(shop.contains("data-offer-price=\"183.750 đ\""));
        assertTrue(shop.contains("data-offer-price=\"7,20 đ\""));
        assertTrue(shop.contains("data-original-price=\"245.000 đ\""));
        assertTrue(shop.contains("Sách hay &amp; đáng đọc"));

        var detail = new ExtendedModelMap();
        assertEquals("BookDetail", controller.bookDetail(1, detail, request.getSession()));
        String rendered = engine.process(Files.readString(Path.of("src/main/resources/templates/BookDetail.html")),
                new WebContext(exchange, Locale.ROOT, detail));
        assertTrue(rendered.contains("183.750 đ"));
        assertTrue(rendered.contains("7,20 đ"));
        assertTrue(rendered.contains("Sách hay &amp; đáng đọc"));
        verify(history, times(1)).save(any());

        var forum = new ExtendedModelMap();
        forum.addAttribute("posts", List.of(review));
        forum.addAttribute("allBooks", List.of(book));
        forum.addAttribute("activeTab", "reviews");
        forum.addAttribute("userRealmMap", detail.get("reviewRealmMap"));
        forum.addAttribute("currentUser", buyer);
        String renderedForum = engine.process(Files.readString(Path.of("src/main/resources/templates/Forum.html")),
                new WebContext(exchange, Locale.ROOT, forum));
        assertTrue(renderedForum.contains("4/5"));
        assertTrue(renderedForum.contains("Sách hay &amp; đáng đọc"));
    }

    private Books book(int id, double price, Categories category) {
        var book = new Books();
        book.setId(id);
        book.setTitle("Sách " + id);
        book.setPrice(price);
        book.setQuantity(10);
        book.setCategories(category);
        return book;
    }

    private Orders order(Books book, String status, int quantity) {
        var detail = new OrderDetails();
        detail.setBook(book);
        detail.setQuantity(quantity);
        var order = new Orders();
        order.setStatus(status);
        order.setOrderDetails(List.of(detail));
        return order;
    }
}
