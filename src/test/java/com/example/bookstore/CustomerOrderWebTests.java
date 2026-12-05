package com.example.bookstore;

import com.example.bookstore.Config.AuthInterceptor;
import com.example.bookstore.Controller.LoginController;
import com.example.bookstore.Controller.OrdersController;
import com.example.bookstore.Controller.ShopController;
import com.example.bookstore.Entity.Books;
import com.example.bookstore.Entity.Orders;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Repository.UserRepository;
import com.example.bookstore.Response.LoginReponse;
import com.example.bookstore.Service.BooksService;
import com.example.bookstore.Service.LoginService;
import com.example.bookstore.Service.OrderPricing;
import com.example.bookstore.Service.OrderRejectedException;
import com.example.bookstore.Service.OrdersService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CustomerOrderWebTests {
    private final UserRepository users = mock(UserRepository.class);
    private final OrdersService orders = mock(OrdersService.class);
    private final LoginService login = mock(LoginService.class);
    private final MockHttpSession session = new MockHttpSession();
    private final User buyer = new User();
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        var shop = new ShopController();
        var loginController = new LoginController();
        var admin = new OrdersController();
        var books = mock(BooksService.class);
        var book = new Books();
        book.setId(1);
        book.setTitle("Sách thử nghiệm");
        book.setPrice(245000);
        book.setQuantity(10);
        when(books.getById(1)).thenReturn(book);
        buyer.setId(7);
        buyer.setRole("USER");
        when(users.findById(7)).thenReturn(Optional.of(buyer));
        ReflectionTestUtils.setField(shop, "booksService", books);
        ReflectionTestUtils.setField(shop, "ordersService", orders);
        ReflectionTestUtils.setField(shop, "userRepository", users);
        ReflectionTestUtils.setField(loginController, "loginService", login);
        ReflectionTestUtils.setField(loginController, "userRepository", users);
        ReflectionTestUtils.setField(admin, "ordersService", orders);
        mvc = MockMvcBuilders.standaloneSetup(shop, loginController, admin)
                .addInterceptors(new AuthInterceptor()).build();
    }

    @Test
    void guestCanShopAndLoginResumesCheckoutWithoutLosingCart() throws Exception {
        mvc.perform(post("/shop/cart/add").session(session).param("bookId", "1").param("quantity", "4"))
                .andExpect(redirectedUrl("/shop/cart"));
        mvc.perform(post("/shop/cart/quantity").session(session).param("bookId", "1").param("quantity", "2"))
                .andExpect(jsonPath("$.cartCount").value(2)).andExpect(jsonPath("$.quote.discountPercent").value(0));
        mvc.perform(get("/shop/cart/remove/1").session(session)).andExpect(redirectedUrl("/shop/cart"));
        mvc.perform(post("/shop/cart/add").session(session).param("bookId", "1").param("quantity", "4"))
                .andExpect(redirectedUrl("/shop/cart"));
        mvc.perform(get("/shop/checkout").session(session)).andExpect(redirectedUrl("/login?required=true"));
        mvc.perform(get("/login").session(session).param("required", "true"))
                .andExpect(model().attribute("error", "Vui lòng đăng nhập để tiếp tục thanh toán!"));
        mvc.perform(checkoutPost(session)).andExpect(redirectedUrl("/login?required=true"));
        verifyNoInteractions(orders);

        when(login.authenticate(any(), anyString())).thenReturn(new LoginReponse(false, "Sai mật khẩu"),
                new LoginReponse(true, null, buyer));
        mvc.perform(loginPost()).andExpect(view().name("Login"));
        assertEquals(Map.of(1, 4), session.getAttribute("cart"));
        String oldSessionId = session.getId();
        mvc.perform(loginPost()).andExpect(redirectedUrl("/shop/checkout"));
        assertNotEquals(oldSessionId, session.getId());
        var checkout = mvc.perform(get("/shop/checkout").session(session)).andExpect(view().name("Checkout"))
                .andReturn().getModelAndView().getModel();
        var order = new Orders();
        order.setId(91);
        order.setUser(buyer);
        when(orders.confirmOrder(eq(7), anyString(), eq(Map.of(1, 4)), eq((OrderPricing.Quote) checkout.get("quote"))))
                .thenReturn(order);
        mvc.perform(checkoutPost(session).param("checkoutToken", (String) checkout.get("checkoutToken")))
                .andExpect(redirectedUrl("/shop/order-success/91"));
        verify(orders).confirmOrder(eq(7), anyString(), eq(Map.of(1, 4)), any());
        assertNull(session.getAttribute("cart"));
    }

    @Test
    void expiredSessionOrDeletedAccountCannotSubmitCheckout() throws Exception {
        session.setAttribute("currentUser", buyer);
        mvc.perform(post("/shop/cart/add").session(session).param("bookId", "1"));
        var view = mvc.perform(get("/shop/checkout").session(session)).andReturn().getModelAndView();
        String token = (String) view.getModel().get("checkoutToken");
        mvc.perform(checkoutPost(new MockHttpSession()).param("checkoutToken", token))
                .andExpect(redirectedUrl("/login?required=true"));
        when(users.findById(7)).thenReturn(Optional.empty());
        mvc.perform(checkoutPost(session).param("checkoutToken", token))
                .andExpect(redirectedUrl("/login?required=true"));
        assertNull(session.getAttribute("currentUser"));
        assertEquals(Map.of(1, 1), session.getAttribute("cart"));
        verify(orders, never()).confirmOrder(any(), any(), any(), any());
    }

    @Test
    void adminAndStaffKeepTheirLandingPages() throws Exception {
        session.setAttribute("resumeCheckout", true);
        var privileged = new User();
        privileged.setRole("ADMIN");
        when(login.authenticate(any(), anyString())).thenReturn(new LoginReponse(true, null, privileged));
        mvc.perform(loginPost()).andExpect(redirectedUrl("/books/hienthi"));
        privileged.setRole("STAFF");
        session.setAttribute("resumeCheckout", true);
        mvc.perform(loginPost()).andExpect(redirectedUrl("/admin/orders"));
    }

    @Test
    void protectsOrderViewsAndRequiresSessionCsrfTokenForCancellation() throws Exception {
        mvc.perform(get("/shop/order-success/81")).andExpect(redirectedUrl("/login?required=true"));
        mvc.perform(get("/shop/orders/81")).andExpect(redirectedUrl("/login?required=true"));
        mvc.perform(get("/shop/my-orders")).andExpect(redirectedUrl("/login?required=true"));
        mvc.perform(post("/shop/orders/81/cancel")).andExpect(redirectedUrl("/login?required=true"));
        verifyNoInteractions(orders);

        session.setAttribute("currentUser", buyer);
        mvc.perform(get("/shop/order-success/81").session(session)).andExpect(status().isNotFound());
        mvc.perform(get("/shop/orders/81").session(session)).andExpect(status().isNotFound());
        mvc.perform(get("/admin/orders/81").session(session)).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/shop/orders/81/cancel").session(session)).andExpect(status().isMethodNotAllowed());
        String token = (String) mvc.perform(get("/shop/my-orders").session(session)).andExpect(view().name("MyOrders"))
                .andReturn().getModelAndView().getModel().get("cancelToken");
        for (String badToken : new String[]{"", "incorrect"}) {
            mvc.perform(post("/shop/orders/81/cancel").session(session).param("cancelToken", badToken))
                    .andExpect(flash().attributeExists("errorMessage"));
        }
        var otherSession = new MockHttpSession();
        otherSession.setAttribute("currentUser", buyer);
        mvc.perform(post("/shop/orders/81/cancel").session(otherSession).param("cancelToken", token))
                .andExpect(flash().attributeExists("errorMessage"));
        verify(orders, never()).cancelCustomerOrder(any(), anyInt());

        doThrow(new OrderRejectedException("Đơn hàng đang giao và không còn được phép hủy."))
                .when(orders).cancelCustomerOrder(81, 7);
        mvc.perform(post("/shop/orders/81/cancel").session(session).param("cancelToken", token).param("userId", "99"))
                .andExpect(flash().attribute("errorMessage", "Đơn hàng đang giao và không còn được phép hủy."));
        mvc.perform(post("/shop/orders/91/cancel").session(session).param("cancelToken", token))
                .andExpect(flash().attributeExists("successMessage")).andExpect(redirectedUrl("/shop/my-orders"));
        var owned = new Orders();
        owned.setId(91);
        owned.setStatus("CANCELLED");
        when(orders.getCustomerOrder(91, 7)).thenReturn(owned);
        mvc.perform(get("/shop/orders/91").session(session)).andExpect(view().name("OrderDetail"))
                .andExpect(model().attribute("customerOrderView", true));
        mvc.perform(get("/shop/order-success/91").session(session)).andExpect(view().name("OrderSuccess"));
    }

    private MockHttpServletRequestBuilder checkoutPost(MockHttpSession checkoutSession) {
        return post("/shop/checkout").session(checkoutSession).param("userId", "99")
                .param("fullName", "Nguyễn Văn An").param("phone", "0912345678").param("address", "Địa chỉ mẫu");
    }

    private MockHttpServletRequestBuilder loginPost() {
        return post("/login").session(session).param("username", "buyer").param("password", "password");
    }
}
