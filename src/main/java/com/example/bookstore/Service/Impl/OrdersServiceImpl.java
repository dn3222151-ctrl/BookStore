package com.example.bookstore.Service.Impl;

import com.example.bookstore.Entity.Books;
import com.example.bookstore.Entity.OrderDetails;
import com.example.bookstore.Entity.Orders;
import com.example.bookstore.Entity.OrderStatus;
import com.example.bookstore.Service.OrderRejectedException;
import com.example.bookstore.Entity.User;
import com.example.bookstore.Repository.BooksRepository;
import com.example.bookstore.Repository.OrdersRepository;
import com.example.bookstore.Repository.UserRepository;
import com.example.bookstore.Service.OrdersService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;

@Service
public class OrdersServiceImpl implements OrdersService {

    @Autowired
    private OrdersRepository ordersRepository;

    @Autowired
    private BooksRepository booksRepository;

    @Autowired
    private UserRepository userRepository;

    @Override
    public List<Orders> getAllOrders() {
        return ordersRepository.findAllByOrderByOrderDateDesc();
    }

    @Override
    public List<Orders> getOrdersByStatus(String status) {
        if (status == null || status.trim().isEmpty() || status.equalsIgnoreCase("ALL")) {
            return getAllOrders();
        }
        return ordersRepository.findByStatusOrderByOrderDateDesc(status.trim());
    }

    @Override
    public List<Orders> searchOrders(String keyword, String status) {
        String term = keyword == null ? "" : keyword.strip();
        String pattern = term.isEmpty() ? null : "%" + term.replace("!", "!!")
                .replace("%", "!%").replace("_", "!_").replace("[", "![") + "%";
        String searchStatus = status == null ? "" : status.strip().toUpperCase(Locale.ROOT);
        return ordersRepository.searchOrders(pattern, searchStatus.isEmpty() || "ALL".equals(searchStatus) ? null : searchStatus);
    }

    @Override
    public Orders getOrderById(Integer id) {
        return ordersRepository.findById(id).orElse(null);
    }

    @Override
    public List<Orders> getOrdersByUserId(Integer userId) {
        return ordersRepository.findByUserIdOrderByOrderDateDesc(userId);
    }

    @Override
    @Transactional
    public Orders createOrder(Integer userId, String shippingAddress, Map<Integer, Integer> cartItems) {
        return createOrder(userId, shippingAddress, cartItems, 0);
    }

    @Override
    @Transactional
    public Orders createOrder(Integer userId, String shippingAddress, Map<Integer, Integer> cartItems, int discountPercent) {
        if (cartItems == null || cartItems.isEmpty()) throw new OrderRejectedException("Giỏ hàng đang trống.");
        if (shippingAddress == null || shippingAddress.isBlank() || shippingAddress.length() > 255) {
            throw new OrderRejectedException("Thông tin giao hàng không hợp lệ.");
        }
        if (discountPercent < 0 || discountPercent > 100) throw new OrderRejectedException("Ưu đãi không hợp lệ.");
        for (var entry : cartItems.entrySet()) {
            if (entry.getKey() == null || entry.getKey() <= 0 || entry.getValue() == null || entry.getValue() <= 0) {
                throw new OrderRejectedException("Giỏ hàng có sách hoặc số lượng không hợp lệ.");
            }
        }

        User user = userId == null ? null : userRepository.findById(userId)
                .orElseThrow(() -> new OrderRejectedException("Tài khoản đặt hàng không tồn tại."));
        Orders order = new Orders();
        order.setUser(user);
        order.setOrderDate(LocalDateTime.now());
        order.setStatus(OrderStatus.PENDING.name());
        order.setShippingAddress(shippingAddress);

        BigDecimal total = BigDecimal.ZERO;
        List<OrderDetails> details = new ArrayList<>();
        for (Integer bookId : cartItems.keySet().stream().sorted().toList()) {
            int quantity = cartItems.get(bookId);
            Books book = lockBook(bookId);
            if (book.getQuantity() < quantity) {
                throw new OrderRejectedException("Sách “" + book.getTitle() + "” chỉ còn " + book.getQuantity() + " cuốn.");
            }
            BigDecimal price = BigDecimal.valueOf(book.getPrice());
            if (price.signum() <= 0) throw new OrderRejectedException("Giá sách “" + book.getTitle() + "” không hợp lệ.");
            total = total.add(price.multiply(BigDecimal.valueOf(quantity)));
            OrderDetails detail = new OrderDetails();
            detail.setOrder(order);
            detail.setBook(book);
            detail.setQuantity(quantity);
            detail.setPrice(book.getPrice());
            details.add(detail);
        }

        BigDecimal discount = total.multiply(BigDecimal.valueOf(discountPercent))
                .movePointLeft(2).setScale(0, java.math.RoundingMode.HALF_UP);
        BigDecimal finalAmount = total.subtract(discount).max(BigDecimal.ZERO);
        if (finalAmount.compareTo(new BigDecimal("9999999999.99")) > 0) {
            throw new OrderRejectedException("Tổng đơn hàng vượt giới hạn cho phép.");
        }
        for (OrderDetails detail : details) {
            Books book = detail.getBook();
            book.setQuantity(book.getQuantity() - detail.getQuantity());
        }
        order.setTotalAmount(finalAmount.doubleValue());
        order.setOrderDetails(details);
        return ordersRepository.saveAndFlush(order);
    }

    @Override
    @Transactional
    public void updateOrderStatus(Integer orderId, String newStatus) {
        OrderStatus next;
        try {
            next = OrderStatus.valueOf(newStatus);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new OrderRejectedException("Trạng thái đơn hàng không hợp lệ.");
        }
        Orders order = ordersRepository.findForUpdate(orderId)
                .orElseThrow(() -> new OrderRejectedException("Đơn hàng không tồn tại."));
        String current = order.getStatus();
        if (next.name().equals(current)) return;
        boolean allowed = switch (next) {
            case CONFIRMED -> "PENDING".equals(current);
            case SHIPPING -> "CONFIRMED".equals(current);
            case COMPLETED -> "SHIPPING".equals(current);
            case CANCELLED -> "PENDING".equals(current) || "CONFIRMED".equals(current) || "SHIPPING".equals(current);
            case PENDING -> false;
        };
        if (!allowed) throw new OrderRejectedException("Không thể chuyển đơn hàng sang trạng thái đã chọn.");

        if (next == OrderStatus.CANCELLED) {
            Map<Integer, Long> quantities = new java.util.TreeMap<>();
            for (OrderDetails detail : order.getOrderDetails()) {
                if (detail.getBook() != null) quantities.merge(detail.getBook().getId(), (long) detail.getQuantity(), Long::sum);
            }
            for (var entry : quantities.entrySet()) {
                Books book = lockBook(entry.getKey());
                long restored = (long) book.getQuantity() + entry.getValue();
                if (restored > Integer.MAX_VALUE) {
                    throw new OrderRejectedException("Không thể hoàn kho sách “" + book.getTitle() + "” vì vượt giới hạn tồn kho.");
                }
                book.setQuantity((int) restored);
            }
        }
        order.setStatus(next.name());
    }

    @Override
    @Transactional
    public void cancelOrder(Integer orderId) {
        updateOrderStatus(orderId, OrderStatus.CANCELLED.name());
    }

    private Books lockBook(Integer bookId) {
        return booksRepository.findForUpdate(bookId)
                .orElseThrow(() -> new OrderRejectedException("Sách mã #" + bookId + " không còn tồn tại."));
    }
}
