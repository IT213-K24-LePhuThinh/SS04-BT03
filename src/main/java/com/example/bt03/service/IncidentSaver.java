package com.example.bt03.service;

import com.example.bt03.entity.IncidentReport;

/**
 * Abstrahng kho lưu IncidentReport.
 * Với JPA ta dùng IncidentRepository extends JpaRepository.
 * Ở đây dùng MemoryIncidentSaver để demo chạy được không cần DB thật,
 * minh họa đúng hành vi save và đánh dấu trạng thái.
 */
public interface IncidentSaver {
    IncidentReport save(IncidentReport entity);
}