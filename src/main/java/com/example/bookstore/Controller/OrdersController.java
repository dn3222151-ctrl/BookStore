package com.example.bookstore.Controller;

import com.example.bookstore.Entity.Orders;
import com.example.bookstore.Entity.OrderStatus;
import com.example.bookstore.Service.OrderRejectedException;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Service.OrdersService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/admin/orders")
public class OrdersController {

    @Autowired
    private OrdersService ordersService;


    @GetMapping
    public String listOrders(@RequestParam(value = "status", required = false) String status,
                             Model model,
                             HttpSession session) {
        List<Orders> orders;
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status) && !isKnownStatus(status)) {
            model.addAttribute("errorMessage", "Trạng thái lọc không hợp lệ.");
            status = null;
        }
        if (status != null && !status.trim().isEmpty() && !status.equalsIgnoreCase("ALL")) {
            orders = ordersService.getOrdersByStatus(status.trim());
        } else {
            orders = ordersService.getAllOrders();
        }

        double totalRevenue = orders.stream()
                .filter(o -> "COMPLETED".equalsIgnoreCase(o.getStatus()))
                .mapToDouble(Orders::getTotalAmount)
                .sum();

        long pendingCount = ordersService.getAllOrders().stream()
                .filter(o -> "PENDING".equalsIgnoreCase(o.getStatus()))
                .count();

        model.addAttribute("orders", orders);
        model.addAttribute("selectedStatus", status != null ? status : "ALL");
        model.addAttribute("totalRevenue", totalRevenue);
        model.addAttribute("pendingCount", pendingCount);
        model.addAttribute("currentUser", session.getAttribute("currentUser"));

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
