package com.bai4.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * IncidentStreamController - REST Controller cung cấp API stream SSE
 * cho hệ thống phân tích sự cố Logistics theo thời gian thực.
 *
 * <p>Sử dụng Spring WebFlux (reactive, non-blocking) kết hợp Spring AI
 * để stream token phản hồi từ LLM về client thông qua Server-Sent Events (SSE).
 *
 * <p>Điểm khác biệt cốt lõi với Spring MVC:
 * <ul>
 *   <li>WebFlux: Non-blocking I/O, event loop (Netty), ít thread, xử lý concurrency cao</li>
 *   <li>MVC: Blocking I/O, mỗi request chiếm 1 thread từ pool → bottleneck với LLM streaming</li>
 * </ul>
 *
 * @author ActionAI Team
 * @version 1.0.0
 */
@RestController
@RequestMapping("/api/v1/incident")
public class IncidentStreamController {

    private static final Logger log = LoggerFactory.getLogger(IncidentStreamController.class);

    private static final DateTimeFormatter TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    /**
     * ChatClient là abstraction của Spring AI để giao tiếp với LLM.
     * Khi dùng streamingChatClient().stream(), nó trả về Flux<String> không blocking.
     */
    private final ChatClient chatClient;

    public IncidentStreamController(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    /**
     * API Endpoint stream SSE phân tích sự cố theo thời gian thực.
     *
     * <p><b>URL:</b> GET /api/v1/incident/stream
     *
     * <p><b>Ví dụ gọi API:</b>
     * <pre>
     * curl -N -H "Accept: text/event-stream" \
     *   "http://localhost:8080/api/v1/incident/stream?rawMessage=Container%20bị%20kẹt&temp=0.7&maxTokens=500"
     * </pre>
     *
     * @param rawMessage  Nội dung sự cố thô từ nhân viên Logistics (bắt buộc)
     * @param temperature Tham số nhiệt độ điều chỉnh độ sáng tạo của AI (0.0 - 1.0, mặc định 0.5)
     *                    - 0.1-0.3: Phân tích chính xác, ít ngẫu nhiên (sự cố nghiêm trọng)
     *                    - 0.5-0.7: Cân bằng (phân tích thông thường)
     *                    - 0.8-1.0: Sáng tạo hơn (gợi ý giải pháp mới)
     * @param maxTokens   Giới hạn số token tối đa trong phản hồi (mặc định 1000)
     * @return Flux&lt;String&gt; stream SSE - mỗi token là một event riêng biệt
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<Flux<String>> streamIncidentAnalysis(
            @RequestParam("rawMessage") String rawMessage,
            @RequestParam(value = "temp", defaultValue = "0.5") double temperature,
            @RequestParam(value = "maxTokens", defaultValue = "1000") int maxTokens) {

        // Log request nhận được
        String timestamp = LocalDateTime.now().format(TIMESTAMP_FORMATTER);
        log.info("[{}] [STREAM-REQUEST] Nhận sự cố mới | temp={} | maxTokens={} | Thread={}",
                timestamp, temperature, maxTokens, Thread.currentThread().getName());
        log.debug("[{}] [STREAM-REQUEST] rawMessage: {}", timestamp, rawMessage);

        // ================================================================
        // 1. BUILD DYNAMIC ChatOptions - Override per-request
        //    OpenAiChatOptions cho phép ghi đè cấu hình ở tầng application.properties
        //    Mỗi request độc lập, không ảnh hưởng lẫn nhau (thread-safe vì immutable)
        // ================================================================
        OpenAiChatOptions dynamicOptions = OpenAiChatOptions.builder()
                .temperature(temperature)   // Ghi đè temperature động
                .maxTokens(maxTokens)       // Ghi đè giới hạn token động
                .build();

        log.debug("[{}] [CHAT-OPTIONS] Đã build dynamic options: temperature={}, maxTokens={}",
                timestamp, temperature, maxTokens);

        // ================================================================
        // 2. BUILD SYSTEM PROMPT - Hệ thống phân tích sự cố Logistics
        // ================================================================
        String systemPrompt = """
                Bạn là chuyên gia phân tích sự cố cho hệ thống Logistics toàn quốc.
                Nhiệm vụ của bạn là:
                1. Phân loại mức độ nghiêm trọng của sự cố (Khẩn cấp / Cao / Trung bình / Thấp)
                2. Xác định nguyên nhân gốc rễ (Root Cause Analysis)
                3. Đề xuất hành động khắc phục ngay lập tức (trong vòng 1 giờ)
                4. Đề xuất biện pháp phòng ngừa dài hạn
                
                Phản hồi phải rõ ràng, súc tích, có cấu trúc rõ ràng bằng tiếng Việt.
                """;

        // ================================================================
        // 3. STREAM RESPONSE - Non-blocking reactive stream
        //    ChatClient.prompt() → .stream() trả về Flux<String>
        //    Mỗi phần tử trong Flux là một token (hoặc chunk) từ LLM
        //    WebFlux tự động backpressure và emit theo tốc độ LLM phản hồi
        // ================================================================
        Flux<String> tokenStream = chatClient
                .prompt()
                .system(systemPrompt)
                .user(rawMessage)
                .options(dynamicOptions)
                .stream()
                .content()
                .doOnSubscribe(sub -> log.info(
                        "[{}] [STREAM-START] Bắt đầu stream | Thread={}",
                        LocalDateTime.now().format(TIMESTAMP_FORMATTER),
                        Thread.currentThread().getName()))
                .doOnNext(token -> log.debug(
                        "[STREAM-TOKEN] '{}'", token))
                .doOnComplete(() -> log.info(
                        "[{}] [STREAM-DONE] Hoàn thành stream phân tích sự cố",
                        LocalDateTime.now().format(TIMESTAMP_FORMATTER)))
                .doOnError(error -> log.error(
                        "[STREAM-ERROR] Lỗi khi stream: {}", error.getMessage(), error));

        // ================================================================
        // 4. BUILD RESPONSE với header quan trọng
        //
        //    X-Accel-Buffering: no → Yêu cầu Nginx KHÔNG buffer response
        //    Nếu thiếu header này, Nginx sẽ tích lũy toàn bộ response rồi
        //    mới gửi về client → phá vỡ mục đích của SSE streaming!
        //
        //    Cache-Control: no-cache → Yêu cầu browser/proxy không cache SSE
        //    Connection: keep-alive  → Giữ kết nối TCP trong suốt quá trình stream
        // ================================================================
        HttpHeaders headers = new HttpHeaders();
        headers.add("X-Accel-Buffering", "no");           // Tắt Nginx buffering
        headers.add("Cache-Control", "no-cache");          // Không cache SSE
        headers.add("Connection", "keep-alive");           // Giữ kết nối mở
        headers.add("X-Request-Timestamp", timestamp);     // Debug header

        log.info("[{}] [RESPONSE-HEADERS] Đã set X-Accel-Buffering=no để bypass Nginx buffer",
                timestamp);

        return ResponseEntity.ok()
                .headers(headers)
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .body(tokenStream);
    }
}
