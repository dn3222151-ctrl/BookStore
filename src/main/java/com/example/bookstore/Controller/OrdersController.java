package com.example.bookstore.Controller;

import com.example.bookstore.Entity.Orders;
import com.example.bookstore.Entity.OrderStatus;
import com.example.bookstore.Service.OrderRejectedException;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Entity.Role;
import com.example.bookstore.Service.OrdersService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Locale;

@Controller
@RequestMapping("/admin/orders")
public class OrdersController {

    @Autowired
    private OrdersService ordersService;

    @GetMapping
    public String listOrders(@RequestParam(value = "status", required = false) String status,
                             @RequestParam(value = "keyword", required = false) String keyword,
                             Model model,
                             HttpSession session) {
        String selectedStatus = status == null || status.isBlank() ? "ALL" : status.strip().toUpperCase(Locale.ROOT);
        if (!"ALL".equals(selectedStatus) && !isKnownStatus(selectedStatus)) {
            model.addAttribute("errorMessage", "Trạng thái lọc không hợp lệ.");
            selectedStatus = "ALL";
        }

        String searchKeyword = keyword == null ? "" : keyword.strip();
        if (searchKeyword.length() > 100) {
            model.addAttribute("keywordError", "Từ khóa tìm kiếm tối đa 100 ký tự.");
            searchKeyword = "";
        }

        List<Orders> orders = ordersService.searchOrders(searchKeyword, selectedStatus);

        User currentUser = (User) session.getAttribute("currentUser");
        boolean canViewRevenue = Role.hasRole(currentUser, Role.ADMIN);
        if (canViewRevenue) {
            double totalRevenue = orders.stream()
                    .filter(order -> OrderStatus.COMPLETED.name().equalsIgnoreCase(order.getStatus()))
                    .mapToDouble(Orders::getTotalAmount)
                    .sum();
            model.addAttribute("totalRevenue", totalRevenue);
        }

        long pendingCount = ordersService.getAllOrders().stream()
                .filter(o -> "PENDING".equalsIgnoreCase(o.getStatus()))
                .count();

        model.addAttribute("orders", orders);
        model.addAttribute("selectedStatus", selectedStatus);
        model.addAttribute("keyword", searchKeyword);
        model.addAttribute("canViewRevenue", canViewRevenue);
        model.addAttribute("pendingCount", pendingCount);
        model.addAttribute("currentUser", currentUser);

        return "AdminOrders";
    }

    @GetMapping("/{id}")
    public String viewOrderDetail(@PathVariable("id") Integer id,
                                  Model model,
                                  HttpSession session) {
        Orders order = ordersService.getOrderById(id);
        if (order == null) {
            return "redirect:/admin/orders";
        }

        model.addAttribute("order", order);
        model.addAttribute("currentUser", session.getAttribute("currentUser"));
        return "OrderDetail";
    }

    @PostMapping("/{id}/status")
    public String updateStatus(@PathVariable("id") Integer id,
                               @RequestParam("status") String status,
                               RedirectAttributes redirectAttributes,
                               HttpSession session) {
        if (!isKnownStatus(status)) {
            redirectAttributes.addFlashAttribute("statusError", "Chọn trạng thái đơn hàng hợp lệ.");
            return "redirect:/admin/orders/" + id;
        }
        try {
            ordersService.updateOrderStatus(id, status);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật trạng thái đơn hàng #" + id + " thành công!");
        } catch (OrderRejectedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không thể cập nhật trạng thái đơn hàng.");
        }

        return "redirect:/admin/orders/" + id;
    }

    @PostMapping("/{id}/cancel")
    public String cancelOrder(@PathVariable("id") Integer id,
                              RedirectAttributes redirectAttributes,
                              HttpSession session) {
        try {
            ordersService.cancelOrder(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã hủy đơn hàng #" + id + " và hoàn lại số lượng sách vào kho!");
        } catch (OrderRejectedException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "Không thể hủy đơn hàng.");
        }

        return "redirect:/admin/orders";
    }
    private boolean isKnownStatus(String status) {
        for (OrderStatus allowed : OrderStatus.values()) {
            if (allowed.name().equals(status)) return true;
        }
        return false;
    }
}
