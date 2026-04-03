package com.baiaaquarios.repository;

import com.baiaaquarios.model.CompetitorPrice;
import com.baiaaquarios.model.CompetitorPrice.Competitor;
import com.baiaaquarios.model.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CompetitorPriceRepository extends JpaRepository<CompetitorPrice, Long> {

    List<CompetitorPrice> findByProduct(Product product);

    Optional<CompetitorPrice> findByProductAndCompetitor(Product product, Competitor competitor);

    @Query("SELECT AVG(cp.price) FROM CompetitorPrice cp WHERE cp.competitor = :competitor AND cp.price IS NOT NULL")
    Double findAveragePriceByCompetitor(Competitor competitor);

    @Query("SELECT cp FROM CompetitorPrice cp WHERE cp.price IS NOT NULL ORDER BY cp.lastChecked DESC")
    List<CompetitorPrice> findAllWithPrices();
}
