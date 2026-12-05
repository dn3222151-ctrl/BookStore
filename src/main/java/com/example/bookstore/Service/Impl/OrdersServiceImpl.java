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
import com.example.bookstore.Service.OrderPricing;
import com.example.bookstore.Service.CultivationHelper;
import com.example.bookstore.Response.CartItem;
import com.example.bookstore.Request.FormRules;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.TreeMap;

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
    public Orders getCustomerOrder(Integer orderId, int customerId) {
        return ordersRepository.findByIdAndUserId(orderId, customerId).orElse(null);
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
        if (userId == null) throw new OrderRejectedException("Vui lòng đăng nhập để đặt hàng.");
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new OrderRejectedException("Tài khoản đặt hàng không tồn tại."));
        return saveOrder(user, shippingAddress, cartItems, null, discountPercent, null);
    }

    @Override
    @Transactional
    public Orders confirmOrder(Integer customerId, String shippingAddress, Map<Integer, Integer> cartItems,
                               OrderPricing.Quote confirmedQuote) {
        if (customerId == null) throw new OrderRejectedException("Vui lòng đăng nhập để đặt hàng.");
        User customer = userRepository.findForCheckout(customerId)
                .orElseThrow(() -> new OrderRejectedException("Tài khoản đặt hàng không tồn tại."));
        var realm = CultivationHelper.calculateForUser(customer, getOrdersByUserId(customerId));
        return saveOrder(customer, shippingAddress, cartItems, realm.name, realm.discountPercent, confirmedQuote);
    }

    private Orders saveOrder(User user, String shippingAddress, Map<Integer, Integer> cartItems,
                             String realmName, int discountPercent, OrderPricing.Quote confirmedQuote) {
        if (cartItems == null || cartItems.isEmpty()) throw new OrderRejectedException("Giỏ hàng đang trống.");
        if (shippingAddress == null || shippingAddress.isBlank() || shippingAddress.length() > FormRules.SHIPPING_LIMIT) {
            throw new OrderRejectedException("Thông tin giao hàng không hợp lệ.");
        }
        if (discountPercent < 0 || discountPercent > 100) throw new OrderRejectedException("Ưu đãi không hợp lệ.");
        for (var entry : cartItems.entrySet()) {
            if (entry.getKey() == null || entry.getKey() <= 0 || entry.getValue() == null || entry.getValue() <= 0) {
                throw new OrderRejectedException("Giỏ hàng có sách hoặc số lượng không hợp lệ.");
            }
        }

        Orders order = new Orders();
        order.setUser(user);
        order.setOrderDate(LocalDateTime.now());
        order.setStatus(OrderStatus.PENDING.name());

        List<OrderDetails> details = new ArrayList<>();
        List<CartItem> items = new ArrayList<>();
        for (Integer bookId : cartItems.keySet().stream().sorted().toList()) {
            int quantity = cartItems.get(bookId);
            Books book = lockBook(bookId);
            if (book.getQuantity() < quantity) {
                throw new OrderRejectedException("Sách “" + book.getTitle() + "” chỉ còn " + book.getQuantity() + " cuốn.");
            }
            CartItem item = new CartItem(bookId, book, quantity);
            if (item.getUnitPrice().signum() <= 0) throw new OrderRejectedException("Giá sách “" + book.getTitle() + "” không hợp lệ.");
            items.add(item);
            OrderDetails detail = new OrderDetails();
            detail.setOrder(order);
            detail.setBook(book);
            detail.setQuantity(quantity);
            detail.setPrice(book.getPrice());
            details.add(detail);
        }

        var quote = OrderPricing.quote(items, realmName, discountPercent);
        if (realmName != null && !quote.equals(confirmedQuote)) {
            throw new OrderRejectedException("Giá sách, tồn kho hoặc ưu đãi đã thay đổi. Vui lòng kiểm tra lại và xác nhận số tiền mới.");
        }
        String shippingWithDiscount = shippingAddress + quote.discountNote();
        if (shippingWithDiscount.length() > FormRules.SHIPPING_LIMIT) {
            throw new OrderRejectedException("Thông tin giao hàng vượt 255 ký tự khi ghép với ưu đãi.");
        }
        order.setShippingAddress(shippingWithDiscount);
        if (quote.finalAmount().compareTo(new BigDecimal("9999999999.99")) > 0) {
            throw new OrderRejectedException("Tổng đơn hàng vượt giới hạn cho phép.");
        }
        for (OrderDetails detail : details) {
            Books book = detail.getBook();
            book.setQuantity(book.getQuantity() - detail.getQuantity());
        }
        order.setTotalAmountDecimal(quote.finalAmount());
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

        if (next == OrderStatus.CANCELLED) cancelLockedOrder(order);
        else order.setStatus(next.name());
    }

    @Override
    @Transactional
    public void cancelOrder(Integer orderId) {
        updateOrderStatus(orderId, OrderStatus.CANCELLED.name());
    }

    @Override
    @Transactional
    public void cancelCustomerOrder(Integer orderId, int customerId) {
        Orders order = ordersRepository.findForUpdate(orderId)
                .orElseThrow(() -> new OrderRejectedException("Không tìm thấy đơn hàng của bạn."));
        if (order.getUser() == null || order.getUser().getId() != customerId) {
            throw new OrderRejectedException("Không tìm thấy đơn hàng của bạn.");
        }
        switch (order.getStatus() == null ? "" : order.getStatus()) {
            case "PENDING", "CONFIRMED" -> cancelLockedOrder(order);
            case "SHIPPING" -> throw new OrderRejectedException("Đơn hàng đang giao và không còn được phép hủy.");
            case "COMPLETED" -> throw new OrderRejectedException("Đơn hàng đã hoàn thành và không thể hủy.");
            case "CANCELLED" -> throw new OrderRejectedException("Đơn hàng này đã được hủy.");
            default -> throw new OrderRejectedException("Đơn hàng không thể hủy ở trạng thái hiện tại.");
        }
    }

    private void cancelLockedOrder(Orders order) {
        Map<Integer, Long> quantities = new TreeMap<>();
        for (OrderDetails detail : order.getOrderDetails()) {
            if (detail.getBook() == null || detail.getQuantity() <= 0) {
                throw new OrderRejectedException("Chi tiết đơn hàng không hợp lệ để hoàn kho.");
            }
            quantities.merge(detail.getBook().getId(), (long) detail.getQuantity(), Long::sum);
        }
        for (var entry : quantities.entrySet()) {
            Books book = lockBook(entry.getKey());
            long restored = (long) book.getQuantity() + entry.getValue();
            if (book.getQuantity() < 0 || restored > Integer.MAX_VALUE) {
                throw new OrderRejectedException("Không thể hoàn kho sách “" + book.getTitle() + "” vì tồn kho ngoài giới hạn.");
            }
            book.setQuantity((int) restored);
        }
        order.setStatus(OrderStatus.CANCELLED.name());
    }

    private Books lockBook(Integer bookId) {
        return booksRepository.findForUpdate(bookId)
                .orElseThrow(() -> new OrderRejectedException("Sách mã #" + bookId + " không còn tồn tại."));
    }
}
