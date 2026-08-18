# Bài 4: Spring WebFlux Incident Stream API

## Giới thiệu

REST API phân tích sự cố Logistics theo thời gian thực sử dụng **Spring WebFlux + Spring AI**, stream token phản hồi từ LLM về client thông qua **Server-Sent Events (SSE)** với cấu hình động `temperature` và `maxTokens` per-request.

## Công nghệ sử dụng

| Công nghệ | Phiên bản | Mục đích |
|---|---|---|
| Spring Boot | 3.3.5 | Framework chính |
| Spring WebFlux | 6.1.x | Reactive web, SSE streaming |
| Spring AI | 1.0.0 | Tích hợp LLM (OpenAI) |
| Java | 17 | Ngôn ngữ lập trình |
| Netty | 4.1.x | Embedded server (non-blocking) |
| Reactor | 3.6.x | Reactive Streams (Flux/Mono) |

## Cấu trúc project

```
bai4/
├── src/
│   └── main/
│       ├── java/com/bai4/
│       │   ├── Bai4Application.java              # Entry point
│       │   └── controller/
│       │       └── IncidentStreamController.java  # 🎯 Controller trọng tâm
│       └── resources/
│           └── application.properties             # Cấu hình Spring AI
├── build.gradle                                   # Dependencies
├── PERFORMANCE_ANALYSIS.md                        # 📊 Bài phân tích hiệu năng
└── README.md                                      # Tài liệu này
```

## Cấu hình

### 1. Thiết lập API Key

Tạo file `.env` hoặc export biến môi trường:

```bash
# Windows PowerShell
$env:OPENAI_API_KEY = "sk-your-api-key-here"

# Linux/macOS
export OPENAI_API_KEY=sk-your-api-key-here
```

Hoặc sửa trực tiếp trong `application.properties`:

```properties
spring.ai.openai.api-key=sk-your-api-key-here
```

### 2. Chạy ứng dụng

```bash
# Chạy với Gradle Wrapper
./gradlew bootRun

# Hoặc trên Windows
gradlew.bat bootRun
```

## API Endpoint

### `GET /api/v1/incident/stream`

**Mô tả:** Stream phân tích sự cố theo thời gian thực qua SSE

**Request Parameters:**

| Tham số | Kiểu | Mặc định | Mô tả |
|---|---|---|---|
| `rawMessage` | String | (bắt buộc) | Nội dung sự cố thô từ nhân viên |
| `temp` | double | `0.5` | Nhiệt độ AI (0.0-1.0) |
| `maxTokens` | int | `1000` | Giới hạn token tối đa |

**Response:** `text/event-stream` (SSE)

**Response Headers:**
```
Content-Type: text/event-stream
X-Accel-Buffering: no
Cache-Control: no-cache
Connection: keep-alive
```

## Ví dụ gọi API

### Dùng curl (Linux/macOS/Git Bash)

```bash
# Sự cố nghiêm trọng - temp thấp để phân tích chính xác
curl -N \
  -H "Accept: text/event-stream" \
  "http://localhost:8080/api/v1/incident/stream?rawMessage=Container%20lạnh%20mất%20điện%20tại%20cảng%20HCM%2C%20ảnh%20hưởng%20500%20tấn%20hàng%20đông%20lạnh&temp=0.2&maxTokens=800"

# Phân tích thông thường
curl -N \
  -H "Accept: text/event-stream" \
  "http://localhost:8080/api/v1/incident/stream?rawMessage=Xe%20tải%20chạy%20chậm%20trên%20quốc%20lộ%201A&temp=0.5&maxTokens=500"
```

### Dùng PowerShell (Windows)

```powershell
$uri = "http://localhost:8080/api/v1/incident/stream?rawMessage=Container+bi+ket+tai+cang+Hai+Phong&temp=0.5&maxTokens=1000"
Invoke-WebRequest -Uri $uri -Headers @{"Accept"="text/event-stream"} -Method GET
```

### Dùng HTTPie

```bash
http --stream GET "http://localhost:8080/api/v1/incident/stream" \
  rawMessage=="Container bị kẹt" \
  temp==0.3 \
  maxTokens==600
```

## Ví dụ Output SSE

```
data: **Phân tích sự cố:**

data: **Mức độ nghiêm trọng:** KHẨN CẤP

data: **Nguyên nhân:** Mất điện đột ngột tại kho lạnh

data: **Hành động ngay:**
data: 1. Kích hoạt máy phát điện dự phòng
data: 2. Kiểm tra nhiệt độ container mỗi 15 phút
data: 3. Liên hệ nhà cung cấp điện khẩn cấp

data: **Phòng ngừa dài hạn:**
data: - Lắp đặt UPS dự phòng công suất lớn
data: - Hệ thống cảnh báo nhiệt độ tự động
```

## Bài Phân Tích Hiệu Năng

Xem chi tiết tại: [PERFORMANCE_ANALYSIS.md](./PERFORMANCE_ANALYSIS.md)

**Tóm tắt:**
- WebFlux dùng **8 threads** (CPU × 2) để xử lý **hàng nghìn** concurrent streams
- MVC cần **1 thread/request** → bottleneck ở ~200 concurrent connections
- **X-Accel-Buffering: no** ngăn Nginx buffer SSE, đảm bảo token đến client ngay lập tức

## Tác giả

- **Khoá học:** ActionAI - Session 04
- **Bài số:** 04
