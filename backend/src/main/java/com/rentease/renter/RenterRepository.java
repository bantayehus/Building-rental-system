package com.rentease.renter;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface RenterRepository extends JpaRepository<Renter, UUID> {
    @Query("select r from Renter r where (:q is null or lower(r.fullName) like :q or lower(r.phone) like :q " +
           "or lower(coalesce(r.email, '')) like :q or lower(coalesce(r.idNumber, '')) like :q)")
    Page<Renter> search(@Param("q") String q, Pageable pageable);

    List<Renter> findAllByOrderByFullNameAsc();

    java.util.Optional<Renter> findFirstByPhone(String phone);
}
