package com.financialtrap.repository;

import com.financialtrap.model.Upload;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface UploadRepository extends JpaRepository<Upload, Long> {
    List<Upload> findByAccountIdOrderByUploadedAtDesc(Long accountId);
    List<Upload> findAllByOrderByUploadedAtDesc();
}
