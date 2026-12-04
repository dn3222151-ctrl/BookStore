package com.example.bookstore.Repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

import com.example.bookstore.Entity.Orders;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrdersRepository extends JpaRepository<Orders, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Orders o where o.id = :id")
    Optional<Orders> findForUpdate(@Param("id") Integer id);

    List<Orders> findAllByOrderByOrderDateDesc();
    List<Orders> findByUserIdOrderByOrderDateDesc(Integer userId);
    List<Orders> findByStatusOrderByOrderDateDesc(String status);
}

