package com.example.bookstore.Service;

import com.example.bookstore.Entity.Orders;

import java.util.List;
import java.util.Map;

public interface OrdersService {

    List<Orders> getAllOrders();

    List<Orders> getOrdersByStatus(String status);

    List<Orders> searchOrders(String keyword, String status);

    Orders getOrderById(Integer id);

    Orders getCustomerOrder(Integer orderId, int customerId);

    List<Orders> getOrdersByUserId(Integer userId);

    Orders createOrder(Integer userId, String shippingAddress, Map<Integer, Integer> cartItems);

    Orders createOrder(Integer userId, String shippingAddress, Map<Integer, Integer> cartItems, int discountPercent);

    Orders confirmOrder(Integer customerId, String shippingAddress, Map<Integer, Integer> cartItems,
                        OrderPricing.Quote confirmedQuote);

    void updateOrderStatus(Integer orderId, String newStatus);

    void cancelOrder(Integer orderId);

    void cancelCustomerOrder(Integer orderId, int customerId);
}
