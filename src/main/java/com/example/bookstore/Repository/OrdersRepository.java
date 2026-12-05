package com.example.bookstore.Repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

import com.example.bookstore.Entity.Orders;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OrdersRepository extends JpaRepository<Orders, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Orders o where o.id = :id")
    Optional<Orders> findForUpdate(@Param("id") Integer id);


    List<Orders> findAllByOrderByOrderDateDesc();

    List<Orders> findByUserIdOrderByOrderDateDesc(Integer userId);

    Optional<Orders> findByIdAndUserId(Integer id, Integer userId);

    List<Orders> findByStatusOrderByOrderDateDesc(String status);

    @Query("""
            select o from Orders o
            left join fetch o.user u
            where (:status is null or upper(o.status) = :status)
              and (:pattern is null or cast(o.id as string) like :pattern escape '!'
                   or lower(u.fullName) like lower(:pattern) escape '!')
            order by o.orderDate desc, o.id desc
            """)
    List<Orders> searchOrders(@Param("pattern") String pattern, @Param("status") String status);
}
