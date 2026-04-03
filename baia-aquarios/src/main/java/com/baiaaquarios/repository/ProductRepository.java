package com.baiaaquarios.repository;

import com.baiaaquarios.model.Category;
import com.baiaaquarios.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findByNameIgnoreCase(String name);

    @Query("SELECT DISTINCT p FROM Product p LEFT JOIN FETCH p.competitorPrices LEFT JOIN FETCH p.category ORDER BY p.category.name, p.name")
    List<Product> findAllWithCompetitorPrices();

    @Query("SELECT DISTINCT p FROM Product p LEFT JOIN FETCH p.competitorPrices LEFT JOIN FETCH p.category WHERE p.category.id = :categoryId ORDER BY p.name")
    List<Product> findByCategoryIdWithPrices(@Param("categoryId") Long categoryId);

    @Query("SELECT DISTINCT p FROM Product p LEFT JOIN FETCH p.competitorPrices LEFT JOIN FETCH p.category WHERE LOWER(p.name) LIKE LOWER(CONCAT('%', :query, '%')) ORDER BY p.name")
    List<Product> searchByName(@Param("query") String query);

    List<Product> findByCategory(Category category);
}
