package com.rentease.expense;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface ExpenseRepository extends JpaRepository<Expense, UUID> {

    @EntityGraph(attributePaths = "building")
    @Query("select e from Expense e left join e.building b where (:buildingId is null or b.id = :buildingId) " +
           "and (:category is null or e.category = :category) " +
           "and (cast(:from as date) is null or e.expenseDate >= :from) and (cast(:to as date) is null or e.expenseDate <= :to) " +
           "and (:q is null or lower(coalesce(e.vendor, '')) like :q or lower(coalesce(e.description, '')) like :q)")
    Page<Expense> search(@Param("buildingId") UUID buildingId, @Param("category") String category,
                         @Param("from") LocalDate from, @Param("to") LocalDate to, @Param("q") String q, Pageable pageable);

    @Query("select coalesce(sum(e.amount), 0) from Expense e where e.expenseDate between :from and :to")
    BigDecimal sumBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** [buildingId or null, buildingName or null, amount] */
    @Query("select b.id, b.name, coalesce(sum(e.amount), 0) from Expense e left join e.building b " +
           "where e.expenseDate between :from and :to group by b.id, b.name")
    List<Object[]> sumByBuilding(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select e.category, coalesce(sum(e.amount), 0) from Expense e where e.expenseDate between :from and :to group by e.category order by 2 desc")
    List<Object[]> sumByCategory(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
