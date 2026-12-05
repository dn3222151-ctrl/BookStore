package com.example.bookstore;

import com.example.bookstore.Controller.ShopController;
import com.example.bookstore.Entity.Books;
import com.example.bookstore.Service.BooksService;
import com.example.bookstore.Service.CultivationHelper;
import com.example.bookstore.Service.OrderPricing;
import com.example.bookstore.Service.OrdersService;
import com.example.bookstore.Service.OrderRejectedException;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Repository.UserRepository;
import java.math.BigDecimal;
import java.util.Optional;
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
        assertMoney("75000", quote(model).subtotal());
    }

    @Test
    void invalidShippingStaysOnCheckoutAndDoesNotChangeCartOrStock() throws Exception {
        signIn();
        var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(controller).build();
        mvc.perform(post("/shop/checkout").session(session)
                        .param("fullName", "123")
                        .param("phone", "09123ABC78")
                        .param("address", "Địa chỉ mẫu"))
                .andExpect(status().isOk())
                .andExpect(view().name("Checkout"))
                .andExpect(model().attributeHasFieldErrors("checkoutInput", "fullName", "phone"));
        assertEquals(5, book.getQuantity());
    }

    @Test
    void rendersCartControlsAndCheckoutWithoutLosingTheme() throws Exception {
        signIn();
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
        signIn();
        var increased = controller.updateCartQuantity(1, 5, session).getBody();
        assertMoney("375000", increased.quote().subtotal());
        assertEquals(5, increased.cartCount());
        assertMoney("375000", increased.items().get(0).subtotal());
        var cart = new ExtendedModelMap();
        assertEquals("Cart", controller.viewCart(cart, session));
        assertMoney("375000", quote(cart).subtotal());
        var checkout = new ExtendedModelMap();
        assertEquals("Checkout", controller.showCheckout(checkout, session));
        assertMoney("375000", quote(checkout).finalAmount());
        assertMoney("75000", controller.updateCartQuantity(1, 1, session).getBody().quote().subtotal());
        assertEquals(5, book.getQuantity());
    }

    @Test
    void rejectsZeroNegativeOverstockAndStockChanges() {
        signIn();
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

    @Test
    void realmQuoteUsesDatabaseAndRefreshesWhenCheckoutIsRejected() throws Exception {
        book.setPrice(245_000);
        var users = mock(UserRepository.class);
        var orders = mock(OrdersService.class);
        ReflectionTestUtils.setField(controller, "userRepository", users);
        ReflectionTestUtils.setField(controller, "ordersService", orders);
        var principal = new User();
        principal.setId(7);
        var fresh = new User();
        fresh.setId(7);
        fresh.setCustomRealm(CultivationHelper.REALMS[8]);
        when(users.findById(7)).thenReturn(Optional.of(fresh));
        session.setAttribute("currentUser", principal);

        var cart = new ExtendedModelMap();
        controller.viewCart(cart, session);
        assertMoney("183750", quote(cart).finalAmount());
        assertMoney("61250", quote(cart).discountAmount());
        var two = controller.updateCartQuantity(1, 2, session).getBody().quote();
        assertMoney("490000", two.subtotal());
        assertMoney("122500", two.discountAmount());
        assertMoney("367500", two.finalAmount());
        assertMoney("183750", controller.updateCartQuantity(1, 1, session).getBody().quote().finalAmount());
        var checkout = new ExtendedModelMap();
        controller.showCheckout(checkout, session);
        assertEquals(quote(cart), quote(checkout));

        fresh.setCustomRealm(null);
        when(orders.confirmOrder(eq(7), anyString(), anyMap(), eq(quote(checkout))))
                .thenThrow(new OrderRejectedException("Ưu đãi đã thay đổi."));
        var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup(controller).build();
        var result = mvc.perform(post("/shop/checkout").session(session)
                        .param("checkoutToken", (String) checkout.get("checkoutToken"))
                        .param("fullName", "Nguyễn Văn An").param("phone", "0912345678")
                        .param("address", "Địa chỉ mẫu").param("discountPercent", "100").param("finalAmount", "0"))
                .andExpect(view().name("Checkout"))
                .andExpect(model().attributeExists("errorMessage", "checkoutToken"))
                .andReturn().getModelAndView().getModel();
        assertMoney("245000", ((OrderPricing.Quote) result.get("quote")).finalAmount());
        assertNotEquals(checkout.get("checkoutToken"), result.get("checkoutToken"));
        assertEquals(5, book.getQuantity());
    }

    private static OrderPricing.Quote quote(ExtendedModelMap model) {
        return (OrderPricing.Quote) model.get("quote");
    }

    private void signIn() {
        var user = new User();
        user.setId(7);
        var users = mock(UserRepository.class);
        when(users.findById(7)).thenReturn(Optional.of(user));
        ReflectionTestUtils.setField(controller, "userRepository", users);
        ReflectionTestUtils.setField(controller, "ordersService", mock(OrdersService.class));
        session.setAttribute("currentUser", user);
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual), actual::toPlainString);
    }
}
