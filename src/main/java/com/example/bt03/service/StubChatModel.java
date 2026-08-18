package com.example.bt03.service;

import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.ModelRequest;
import org.springframework.ai.model.ModelResponse;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Stub ChatModel giả lập phản hồi của LLM để demo chạy được không cần Ollama/OpenAI.
 * Dùng atomic counter để phân biệt các lần gọi và trả về dữ liệu khác nhau cho mỗi case.
 */
@Component("stubChatModel")
public class StubChatModel implements org.springframework.ai.chat.model.ChatModel {

    private final AtomicInteger callCount = new AtomicInteger(0);

    @Override
    public ChatResponse call(Prompt prompt) {
        int count = callCount.incrementAndGet();
        String userContent = extractUserMessage(prompt);

        // Ghi debug ra file để kiểm tra
        try (PrintWriter pw = new PrintWriter(new FileWriter("stub_debug.txt", true))) {
            pw.println("Call #" + count + ": [" + userContent.substring(0, Math.min(80, userContent.length())) + "]");
        } catch (Exception ignored) {}

        String json;

        if (count == 1) {
            // Case 1: tin nhắn bình thường -> JSON hợp lệ đầy đủ
            json = """
                {
                  "orderCode": "ORD-20260818-001",
                  "licensePlate": "51A-12345",
                  "incidentType": "Tai nan xe khac",
                  "urgency": "HIGH",
                  "description": "Xe bi lat tai km 12 quoc lo 1A",
                  "time": "2026-08-18T14:30:00"
                }
                """;
        } else if (count == 2) {
            // Case 2: LLM bọc JSON trong markdown block
            json = """
                ```json
                {
                  "orderCode": "ORD-MD-001",
                  "licensePlate": "59B-12345",
                  "incidentType": "Xe hoi",
                  "urgency": "MEDIUM",
                  "description": "Test markdown cleanup",
                  "time": "2026-08-18T15:00:00"
                }
                ```
                """;
        } else if (count == 3) {
            // Case 3: LLM thiếu orderCode -> sẽ trigger Defensive Validation
            json = """
                {
                  "licensePlate": "51A-99999",
                  "incidentType": "Tai nan",
                  "urgency": "HIGH",
                  "description": "Test thieu du lieu",
                  "time": "2026-08-18T14:30:00"
                }
                """;
        } else {
            // Case 4+: biển số sai định dạng
            json = """
                {
                  "orderCode": "ORD-INVALID",
                  "licensePlate": "AAA-123",
                  "incidentType": "Tai nan",
                  "urgency": "LOW",
                  "description": "Bien so sai dinh dang",
                  "time": "2026-08-18T16:00:00"
                }
                """;
        }

        var generation = new Generation(
            new org.springframework.ai.chat.messages.AssistantMessage(json));
        return new ChatResponse(List.of(generation));
    }

    private String extractUserMessage(Prompt prompt) {
        return prompt.getInstructions().stream()
            .map(m -> m instanceof org.springframework.ai.chat.messages.AbstractMessage am ? am.getText() : null)
            .filter(s -> s != null)
            .reduce((a, b) -> a + " " + b)
            .orElse("");
    }

    @Override public String call(String message) { return call(new Prompt(message)).getResult().getOutput().getText(); }
    @Override public String call(Message... messages) { return call(new Prompt(messages)).getResult().getOutput().getText(); }
    @Override public ChatOptions getOptions() { return getDefaultOptions(); }
    @Override public ChatOptions getDefaultOptions() { return null; }
    @Override public Flux<ChatResponse> stream(Prompt prompt) { return Flux.fromIterable(List.of(call(prompt))); }
}