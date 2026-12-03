package com.example.bookstore.Repository;

import com.example.bookstore.Entity.Orders;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrdersRepository extends JpaRepository<Orders, Integer> {

    List<Orders> findAllByOrderByOrderDateDesc();

    List<Orders> findByUserIdOrderByOrderDateDesc(Integer userId);

    List<Orders> findByStatusOrderByOrderDateDesc(String status);

    @Query("SELECT o FROM Orders o " +
            "LEFT JOIN o.user u " +
            "WHERE (:status IS NULL OR :status = '' OR UPPER(o.status) = UPPER(:status)) " +
            "AND (:keyword IS NULL OR :keyword = '' " +
            "OR CAST(o.id AS string) LIKE CONCAT('%', :keyword, '%') " +
            "OR LOWER(COALESCE(u.fullName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))) " +
            "ORDER BY o.orderDate DESC")
    List<Orders> searchOrders(
            @Param("keyword") String keyword,
            @Param("status") String status
    );
}