package com.example.bt03.service;

import com.example.bt03.dto.IncidentExtraction;
import com.example.bt03.entity.IncidentReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dịch vụ ETL bóc tách tin nhắn sự cố của tài xế.
 *
 * Bản refactor khắc phục 2 lỗi kinh điển của code gốc:
 *  1. Lỗi bọc Markdown: LLM trả về `json ... ` thay vì JSON thuần -> làm sạch trước khi parse.
 *  2. Lỗi dữ liệu rác: LLM thiếu trường bắt buộc (orderCode, licensePlate...) -> Defensive Validation
 *     thủ công trước khi ánh xạ sang Entity, tránh lỗi NOT NULL.
 *
 * Ngoài ra bổ sung @Transactional (rollback khi lỗi) và logging SLF4J chi tiết.
 */
@Service
public class IncidentETLService {

    private static final Logger log = LoggerFactory.getLogger(IncidentETLService.class);

    private final ChatModel chatModel;

    /**
     * Inject repository ảo (interface trong Memory layer) để demo chạy được không cần DB thật.
     * Trong production sẽ là JPA Repository.
     */
    private final IncidentSaver incidentSaver;

    public IncidentETLService(ChatModel chatModel, IncidentSaver incidentSaver) {
        this.chatModel = chatModel;
        this.incidentSaver = incidentSaver;
    }

    /** Pattern bỏ khối markdown ```json ... ``` (có hoặc không có tag json). */
    private static final Pattern MARKDOWN_BLOCK =
        Pattern.compile("(?s)```(?:json)?\\s*(.*?)```");

    /** Biển số xe VN: 1-2 chữ số + (tùy chọn chữ cái) + dấu gạch + 4-5 số (ví dụ 51A-12345, 59B-12345). */
    private static final Pattern LICENSE_PLATE_PATTERN =
        Pattern.compile("^[0-9]{1,2}[A-Z]?-?[0-9]{4,5}$");

    /** Danh sách mức khẩn cấp hợp lệ. */
    private static final List<String> VALID_URGENCIES = List.of("LOW", "MEDIUM", "HIGH", "CRITICAL");

    @Transactional
    public IncidentReport processReport(String rawMessage) {
        if (rawMessage == null || rawMessage.isBlank()) {
            throw new IllegalArgumentException("Tin nhắn thô không được rỗng");
        }
        log.info("Nhan tin nhan su co: {}", rawMessage);

        // 1. Gọi LLM và lấy chuỗi phản hồi
        BeanOutputConverter<IncidentExtraction> converter =
            new BeanOutputConverter<>(IncidentExtraction.class);
        String formatInstructions = converter.getFormat();
        Prompt prompt = new Prompt(
            "Phan tich tin nhan su co sau: " + rawMessage + "\n" + formatInstructions);
        String response = chatModel.call(prompt).getResult().getOutput().getText();
        log.debug("Phan hoi tho tu LLM: {}", response);

        // 2. Làm sạch chuỗi trước khi parse (bỏ markdown block)
        String cleaned = cleanResponse(response);
        log.info("Da lam sach phan hoi AI truoc khi parse");

        // 3. Bóc tách DTO
        IncidentExtraction dto;
        try {
            dto = converter.convert(cleaned);
        } catch (Exception e) {
            log.error("Khong the parse JSON tu LLM. Context rawMessage={}, cleaned={}",
                rawMessage, cleaned, e);
            throw new IllegalArgumentException("Phan hoi AI khong hop le JSON", e);
        }
        log.info("AI parse thanh cong: {}", dto);

        // 4. Defensive Validation thủ công
        validate(dto);

        // 5. Ánh xạ sang Entity đã hợp lệ
        IncidentReport entity = mapToEntity(dto);
        log.info("Bo bac ta thanh cong, dang luu entity voi orderCode={}",
            entity.getOrderCode());

        // 6. Lưu DB (transaction sẽ rollback nếu lỗi xảy ra)
        return incidentSaver.save(entity);
    }

    /**
     * Xóa khối markdown code fence bao quanh JSON. Cũng trim khoảng trắng dư thừa.
     * Nếu không có markdown thì trả chuỗi gốc đã trim.
     */
    String cleanResponse(String response) {
        if (response == null) {
            return "";
        }
        String cleaned = response.trim();
        Matcher m = MARKDOWN_BLOCK.matcher(cleaned);
        if (m.find()) {
            cleaned = m.group(1).trim();
        }
        return cleaned;
    }

    /**
     * Defensive Validation: kiểm tra thủ công từng trường bắt buộc, định dạng, enum.
     * Dù Spring AI có JSON Schema/Format Instructions, LLM vẫn có thể trả về
     * thiếu trường hoặc sai định dạng nên phải tự kiểm chứng ở tầng logic.
     */
    private void validate(IncidentExtraction dto) {
        if (dto == null) {
            throw new IllegalArgumentException("DTO boc tac bi null");
        }
        if (dto.orderCode() == null || dto.orderCode().isBlank()) {
            throw new IllegalArgumentException("orderCode khong duoc rong");
        }
        if (dto.licensePlate() == null || dto.licensePlate().isBlank()) {
            throw new IllegalArgumentException("licensePlate khong duoc rong");
        }
        if (!LICENSE_PLATE_PATTERN.matcher(dto.licensePlate().trim()).matches()) {
            throw new IllegalArgumentException(
                "licensePlate sai dinh dang: " + dto.licensePlate());
        }
        if (dto.urgency() == null || !VALID_URGENCIES.contains(dto.urgency().trim().toUpperCase())) {
            throw new IllegalArgumentException(
                "urgency khong hop le (can la LOW/MEDIUM/HIGH/CRITICAL): " + dto.urgency());
        }
    }

    private IncidentReport mapToEntity(IncidentExtraction dto) {
        IncidentReport entity = new IncidentReport();
        entity.setOrderCode(dto.orderCode().trim());
        entity.setLicensePlate(dto.licensePlate().trim());
        entity.setIncidentType(dto.incidentType());
        entity.setUrgency(IncidentReport.Urgency.valueOf(dto.urgency().trim().toUpperCase()));
        entity.setDescription(dto.description());
        entity.setReportedTime(dto.time());
        return entity;
    }
}