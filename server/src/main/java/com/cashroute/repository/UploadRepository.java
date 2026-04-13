package com.cashroute.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.cashroute.model.Upload;

import java.util.List;

public interface UploadRepository extends JpaRepository<Upload, Long> {
    List<Upload> findByAccountIdOrderByUploadedAtDesc(Long accountId);

    List<Upload> findAllByOrderByUploadedAtDesc();
}
