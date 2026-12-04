package com.example.bookstore;

import com.example.bookstore.Controller.ShopController;
import com.example.bookstore.Entity.Books;
import com.example.bookstore.Service.BooksService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

class CartQuantityTests {
    private final ShopController controller = new ShopController();
    private final MockHttpSession session = new MockHttpSession();
    private final Books book = new Books();

    @BeforeEach
    void addOneBook() {
        var books = mock(BooksService.class);
        ReflectionTestUtils.setField(controller, "booksService", books);
        book.setId(1);
        book.setTitle("Nhà Giả Kim");
        book.setPrice(75_000);
        book.setQuantity(5);
        when(books.getById(1)).thenReturn(book);
        controller.addToCart(1, 1, session, new RedirectAttributesModelMap());
    }

    @Test
    void handlesMalformedHttpValuesWithoutChangingSession() throws Exception {
        var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new com.example.bookstore.Controller.InputErrorAdvice()).build();
        for (String value : new String[]{"0", "-1", "1.5", "abc", "6", "2147483648"}) {
            mvc.perform(post("/shop/cart/quantity").session(session)
                            .param("bookId", "1").param("quantity", value))
                    .andExpect(status().isBadRequest());
        }
        var model = new ExtendedModelMap();
        controller.viewCart(model, session);
        assertEquals(75_000d, model.get("totalAmount"));
    }

    @Test
    void invalidShippingStaysOnCheckoutAndDoesNotChangeCartOrStock() throws Exception {
        var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(controller).build();
        mvc.perform(post("/shop/checkout").session(session)
                        .param("fullName", "123")
                        .param("phone", "09123ABC78")
                        .param("address", "Địa chỉ mẫu"))
                .andExpect(status().isOk())
                .andExpect(view().name("Checkout"))
                .andExpect(model().attributeHasFieldErrors("checkoutInput", "fullName", "phone"))
                .andExpect(model().attribute("finalAmount", 75_000d));
        assertEquals(5, book.getQuantity());
    }

    @Test
    void rendersCartControlsAndCheckoutWithoutLosingTheme() throws Exception {
        var servlet = new org.springframework.mock.web.MockServletContext();
        var request = new org.springframework.mock.web.MockHttpServletRequest(servlet, "GET", "/shop/cart");
        var exchange = org.thymeleaf.web.servlet.JakartaServletWebApplication.buildApplication(servlet)
                .buildExchange(request, new org.springframework.mock.web.MockHttpServletResponse());
        var engine = new org.thymeleaf.spring6.SpringTemplateEngine();
        engine.setTemplateResolver(new org.thymeleaf.templateresolver.StringTemplateResolver());
        for (String viewName : new String[]{"Cart", "Checkout"}) {
            var model = new ExtendedModelMap();
            if (viewName.equals("Cart")) controller.viewCart(model, session);
            else controller.showCheckout(model, session);
            var path = java.nio.file.Path.of("src/main/resources/templates", viewName + ".html");
            var html = engine.process(java.nio.file.Files.readString(path),
                    new org.thymeleaf.context.WebContext(exchange, java.util.Locale.ROOT, model));
            assertTrue(html.contains("bookstore-theme.js"));
            if (viewName.equals("Cart")) {
                assertTrue(html.contains("data-endpoint=\"/shop/cart/quantity\""));
                assertTrue(html.contains("data-cart-step=\"-1\"") && html.contains("data-cart-step=\"1\""));
            } else {
                assertTrue(html.contains("form=\"checkoutForm\"") && html.contains("name=\"phone\""));
            }
        }
    }

    @Test
    void updatesFromOneToFiveAndBackAndKeepsSessionOnReload() {
        var increased = controller.updateCartQuantity(1, 5, session).getBody();
        assertEquals(375_000, increased.totalAmount());
        assertEquals(5, increased.cartCount());
        assertEquals(375_000, increased.items().get(0).subtotal());
        var cart = new ExtendedModelMap();
        assertEquals("Cart", controller.viewCart(cart, session));
        assertEquals(375_000d, cart.get("totalAmount"));
        var checkout = new ExtendedModelMap();
        assertEquals("Checkout", controller.showCheckout(checkout, session));
        assertEquals(375_000d, checkout.get("finalAmount"));
        assertEquals(75_000, controller.updateCartQuantity(1, 1, session).getBody().totalAmount());
        assertEquals(5, book.getQuantity());
    }

    @Test
    void rejectsZeroNegativeOverstockAndStockChanges() {
        for (int invalid : new int[]{0, -1, 6, Integer.MAX_VALUE}) {
            var response = controller.updateCartQuantity(1, invalid, session);
            assertEquals(400, response.getStatusCode().value());
            assertEquals(1, response.getBody().cartCount());
        }
        book.setQuantity(0);
        assertFalse(controller.updateCartQuantity(1, 1, session).getBody().checkoutAllowed());
        assertEquals("Cart", controller.showCheckout(new ExtendedModelMap(), session));
        controller.removeFromCart(1, session);
        assertEquals("redirect:/shop/cart", controller.showCheckout(new ExtendedModelMap(), session));
        assertEquals(0, book.getQuantity());
    }
}
