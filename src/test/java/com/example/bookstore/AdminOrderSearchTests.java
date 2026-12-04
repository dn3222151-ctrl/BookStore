package com.example.bookstore;

import com.example.bookstore.Controller.OrdersController;
import com.example.bookstore.Entity.Orders;
import com.example.bookstore.Entity.User;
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
import java.util.List;
import java.util.Locale;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminOrderSearchTests {
    @Test
    void rendersCombinedFilterAndExposesRevenueOnlyToAdmin() throws Exception {
        var service = mock(OrdersService.class);
        var controller = new OrdersController();
        ReflectionTestUtils.setField(controller, "ordersService", service);
        var completed = new Orders();
        completed.setStatus("COMPLETED");
        completed.setTotalAmount(75_000);
        when(service.searchOrders("Nguyễn & An", "COMPLETED")).thenReturn(List.of(completed));
        when(service.getAllOrders()).thenReturn(List.of(completed));
        var servlet = new MockServletContext();
        var request = new MockHttpServletRequest(servlet, "GET", "/admin/orders");
        var exchange = JakartaServletWebApplication.buildApplication(servlet)
                .buildExchange(request, new MockHttpServletResponse());
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(new StringTemplateResolver());
        String template = Files.readString(Path.of("src/main/resources/templates/AdminOrders.html"));

        for (String role : List.of(" admin ", "STAFF")) {
            var user = new User();
            user.setRole(role);
            request.getSession().setAttribute("currentUser", user);
            var model = new ExtendedModelMap();
            assertEquals("AdminOrders", controller.listOrders(" completed ", " Nguyễn & An ", model, request.getSession()));
            assertEquals(List.of(completed), model.get("orders"));
            boolean admin = !"STAFF".equals(role);
            assertEquals(admin, model.containsAttribute("totalRevenue"));
            String html = engine.process(template, new WebContext(exchange, Locale.ROOT, model));
            assertTrue(html.contains("status=PENDING&amp;keyword=") && html.contains("%26"));
            assertEquals(admin, html.contains("Doanh Thu Đã Hoàn Thành"));
        }
    }
}
