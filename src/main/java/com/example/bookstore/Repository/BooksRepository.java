package com.example.bookstore.Repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

import com.example.bookstore.Entity.Books;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BooksRepository extends JpaRepository<Books, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Books b where b.id = :id")
    Optional<Books> findForUpdate(@Param("id") Integer id);

    List<Books> findByTitleContainingIgnoreCase(String title);
    List<Books> findByCategoriesId(Integer categoryId);
    List<Books> findByTitleContainingIgnoreCaseAndCategoriesId(String title, Integer categoryId);
}
