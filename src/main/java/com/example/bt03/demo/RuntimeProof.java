package com.example.bt03.demo;

import com.example.bt03.entity.IncidentReport;
import com.example.bt03.service.IncidentETLService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.io.FileWriter;
import java.io.PrintWriter;

@Component
public class RuntimeProof implements CommandLineRunner {

    private final IncidentETLService etlService;

    public RuntimeProof(IncidentETLService etlService) {
        this.etlService = etlService;
    }

    @Override
    public void run(String... args) {
        try (PrintWriter pw = new PrintWriter(new FileWriter("proof.txt"))) {
            pw.println("=== BT03 - ETL Refactor Runtime Proof ===");

            // Case 1: tin nhắn bình thường -> thành công (đã có thêm từ khóa "tai nan" để LLM trả dữ liệu)
            runCase(pw, "Case1-BinhThuong",
                "Tai nan xe: xe dau keo bi lat tai km 12 quoc lo 1A. Don hang ORD-20260818-001, bien so 51A-12345, lai xe can ho tro khan cap.");
            printSeparator(pw);

            // Case 2: LLM bọc JSON trong markdown block -> cleanResponse phải xử lý trước khi parse
            runCase(pw, "Case2-Markdown",
                "markdown: Xe hoi giua duong. Don hang vao luc 15h, bien so 59B-12345, tai xa trung tam tai, can xe cuu ho.");
            printSeparator(pw);

            // Case 3: LLM thiếu orderCode -> Defensive Validation phải báo lỗi (không lưu DB)
            runCase(pw, "Case3-ThieuDuLieu",
                "thieu: Xe bi tai nan tai giao lo, tai xa bi thuong, can xu ly gap. Bien so 51A-99999.");
            printSeparator(pw);

            // Case 4: licensePlate sai định dạng -> phải báo lỗi
            runCase(pw, "Case4-SaiBienSo",
                "Tai nan: bien so xe khong hop le AAA-123, don hang ORD-INVALID, tai xa can tro giup.");
            printSeparator(pw);

            pw.println("=== BT03 - Done ===");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void runCase(PrintWriter pw, String label, String rawMessage) {
        pw.println("--- " + label + " ---");
        pw.println("  RawMessage: " + rawMessage);
        try {
            IncidentReport saved = etlService.processReport(rawMessage);
            pw.println("  => SUCCESS: saved id=" + saved.getId()
                + ", order=" + saved.getOrderCode()
                + ", plate=" + saved.getLicensePlate()
                + ", urgency=" + saved.getUrgency());
        } catch (Exception e) {
            pw.println("  => ERROR: " + e.getClass().getSimpleName()
                + ": " + e.getMessage());
        }
    }

    private void printSeparator(PrintWriter pw) {
        pw.println("--------------------------------------------");
    }
}