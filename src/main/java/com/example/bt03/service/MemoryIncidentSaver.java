package com.example.bt03.service;

import com.example.bt03.entity.IncidentReport;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Memory implementation của IncidentSaver — dùng cho demo không cần DB thật.
 */
@Component
public class MemoryIncidentSaver implements IncidentSaver {

    private final List<IncidentReport> store = new ArrayList<>();
    private final AtomicLong idGen = new AtomicLong(1);

    @Override
    public IncidentReport save(IncidentReport entity) {
        if (entity.getId() == null) {
            entity.setId(idGen.getAndIncrement());
        }
        store.add(entity);
        return entity;
    }
}