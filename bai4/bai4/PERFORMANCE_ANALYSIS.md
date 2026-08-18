# So Sánh Hiệu Năng: Spring WebFlux vs Spring Web MVC khi Tích Hợp LLM Streaming

> **Tác giả:** ActionAI Team | **Phiên bản:** 1.0.0

---

## 1. Tổng Quan Kiến Trúc

### Spring Web MVC (Servlet-based / Blocking)

```
Client Request
      │
      ▼
Servlet Container (Tomcat)
      │
      ▼
Thread Pool (200 threads mặc định)
      │  ← Thread bị BLOCK hoàn toàn trong suốt thời gian chờ LLM
      ▼
LLM API Call (5-30 giây latency)
      │
      ▼  ← Thread vẫn giữ kết nối, không thể phục vụ request khác
Client Response (toàn bộ cùng lúc HOẶC streaming với SseEmitter)
```

### Spring WebFlux (Reactive / Non-Blocking)

```
Client Request
      │
      ▼
Netty Event Loop (số thread = số CPU core * 2)
      │
      ▼
Reactive Pipeline (Flux<String>)
      │  ← Thread KHÔNG bị block, event loop tiếp tục xử lý request khác
      ▼
LLM API Call → Flux<token> (mỗi token emit ngay khi LLM tạo ra)
      │
      ▼  ← Token được đẩy ngay về client, không chờ toàn bộ phản hồi
SSE Stream (từng token một, thời gian thực)
```

---

## 2. So Sánh Chi Tiết Thread Pool

| Tiêu Chí | Spring Web MVC | Spring WebFlux |
|---|---|---|
| **Model I/O** | Blocking (synchronous) | Non-Blocking (asynchronous) |
| **Thread Pool** | Servlet thread pool (200 threads) | Netty event loop (CPU × 2 threads) |
| **Thread per request** | 1 thread bị hold toàn bộ thời gian | Không giữ thread khi chờ I/O |
| **Concurrency** | ~200 concurrent streams max | Hàng nghìn concurrent streams |
| **RAM usage** | Cao (mỗi thread ~1MB stack) | Thấp (ít thread, sử dụng heap) |
| **CPU idle time** | Cao (thread sleep khi chờ LLM) | Thấp (event loop tái sử dụng) |
| **Latency first token** | Tương đương | Tương đương |
| **Streaming UX** | Cần SseEmitter (phức tạp hơn) | Native Flux\<String\> → SSE |

---

## 3. Phân Tích Định Lượng

### Kịch bản: 100 users đồng thời, mỗi LLM response mất 15 giây

#### Spring Web MVC:
```
- Cần 100 threads đang chờ LLM
- Mỗi thread stack ≈ 512KB → 100 × 512KB = 50MB RAM chỉ cho thread stacks
- Nếu thread pool giới hạn 100: request thứ 101 → QUEUE hoặc REJECT
- CPU utilization: ~5-10% (thread sleep, không làm việc gì)
- Throughput: ~6-7 req/s khi đạt giới hạn pool
```

#### Spring WebFlux:
```
- Chỉ dùng 8 threads (4 CPU cores × 2) cho event loop
- LLM call là non-blocking I/O → thread tái sử dụng ngay
- 100 concurrent streams = 100 Flux pipelines, không cần 100 threads
- CPU utilization: event-driven, chỉ dùng CPU khi có data để xử lý
- Throughput: có thể handle 1000+ concurrent streams với cùng tài nguyên
```

---

## 4. Vì Sao WebFlux Phù Hợp Hơn Cho LLM Streaming?

### 4.1 Bản Chất Của LLM Response Là Reactive

LLM tạo token theo từng bước (autoregressive), không batch tất cả rồi mới trả về.
WebFlux's `Flux<String>` ánh xạ tự nhiên vào mô hình này:

```java
// WebFlux: Mỗi token được emit ngay khi LLM tạo ra
Flux<String> tokenStream = chatClient.prompt()
    .user(rawMessage)
    .stream()
    .content();

// Flux lan truyền backpressure: nếu client chậm, upstream cũng chậm
// → Không bị overflow buffer
```

### 4.2 Blocking MVC với SseEmitter - Vấn Đề Thực Tế

```java
// MVC: Thread bị hold trong suốt quá trình streaming
@GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
public SseEmitter streamMVC(@RequestParam String rawMessage) {
    SseEmitter emitter = new SseEmitter(30_000L);
    
    // ⚠️ Thread của ExecutorService bị block toàn bộ 15-30 giây
    executorService.execute(() -> {
        chatModel.stream(new Prompt(rawMessage))
            .forEach(response -> {
                try {
                    emitter.send(response.getResult().getOutput().getContent());
                } catch (IOException e) {
                    emitter.completeWithError(e);
                }
            });
        emitter.complete();
    });
    
    return emitter;
}
// Kết quả: Với 200 concurrent users → cần 200 threads "chờ đợi" LLM
```

### 4.3 WebFlux - Giải Pháp Tối Ưu

```java
// WebFlux: Zero blocking, event-driven
@GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
public Flux<String> streamWebFlux(@RequestParam String rawMessage) {
    return chatClient.prompt()
        .user(rawMessage)
        .stream()
        .content();
    // Không một thread nào bị block!
    // Event loop xử lý khi có data, idle khi không có data
}
```

---

## 5. Kịch Bản Thực Tế: Sự Cố Logistics

### Tình huống: 500 cảng/depot báo sự cố đồng thời giờ cao điểm

| Metric | MVC (Tomcat 200 threads) | WebFlux (Netty 8 threads) |
|---|---|---|
| **Concurrent streams** | Tối đa ~200 | 500+ không vấn đề |
| **Response time req 201** | Queue đợi > 15s | Xử lý ngay lập tức |
| **Memory usage** | ~200MB (thread stacks) | ~16MB (8 threads) |
| **CPU usage khi idle** | Thread context switching | Minimal |
| **First byte latency** | ~200ms + LLM latency | ~50ms + LLM latency |
| **Throughput** | Bottleneck ở 200 req | Scale gần tuyến tính |

---

## 6. Header X-Accel-Buffering: no - Tầm Quan Trọng Thực Tế

### Vấn Đề Khi Thiếu Header Này

```
LLM Server ──token1──token2──token3──▶ Spring App ──SSE──▶ Nginx
                                                              │
                                                      BUFFER: [token1]
                                                              │
                                                      BUFFER: [token1, token2]
                                                              │
                                                      BUFFER: [token1, ..., tokenN]
                                                              │
                                                      Flush khi buffer đầy hoặc connection đóng
                                                              │
                                                              ▼
                                                           Client
                                           (Nhận tất cả cùng lúc sau 15-30s, không streaming!)
```

### Với Header X-Accel-Buffering: no

```
LLM Server ──token1──▶ Spring App ──SSE──▶ Nginx ──▶ Client (ngay lập tức!)
           ──token2──▶                ──SSE──▶ Nginx ──▶ Client (ngay lập tức!)
           ──token3──▶                ──SSE──▶ Nginx ──▶ Client (ngay lập tức!)
```

```java
// Thêm header trong WebFlux
HttpHeaders headers = new HttpHeaders();
headers.add("X-Accel-Buffering", "no");  // Tắt Nginx proxy buffering
headers.add("Cache-Control", "no-cache"); // Không cache SSE events

return ResponseEntity.ok()
    .headers(headers)
    .contentType(MediaType.TEXT_EVENT_STREAM)
    .body(tokenStream);
```

---

## 7. Kết Luận & Khuyến Nghị

### ✅ Dùng WebFlux Khi:
- Streaming LLM responses (SSE, WebSocket)
- High concurrency với I/O-bound operations (HTTP calls, DB queries)
- Microservices với nhiều downstream API calls
- Real-time dashboards, notification systems

### ⚠️ Dùng MVC Khi:
- CRUD đơn giản, không streaming
- Team chưa quen với reactive programming
- Integration với thư viện JDBC/JPA blocking truyền thống
- Logic business phức tạp, debugging dễ hơn với stack trace tuyến tính

### Lời Khuyên Cho Hệ Thống Logistics AI:
> **Kết hợp cả hai:** Dùng WebFlux cho tất cả các endpoint LLM streaming và API gateway,
> dùng MVC cho các admin API CRUD đơn giản. Spring Boot hỗ trợ chạy song song với cấu hình đúng.

---

*Tài liệu này là một phần của Bài 4 - Khoá học ActionAI*
