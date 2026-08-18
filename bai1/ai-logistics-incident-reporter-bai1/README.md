# AI Logistics Incident Reporter - Bài 1 Profiles

## 1. Mục tiêu

Ứng dụng minh họa Hybrid AI bằng Spring Boot + Spring AI:

- `local`: Ollama tại `http://localhost:11434`, model `qwen2.5-coder:7b`.
- `cloud`: OpenRouter theo chuẩn OpenAI-compatible API, model `google/gemini-2.5-flash`.
- Không cần sửa Java code khi chuyển profile.

## 2. Ba file cấu hình

- `application.properties`: tên ứng dụng và profile mặc định.
- `application-local.properties`: cấu hình Ollama.
- `application-cloud.properties`: cấu hình OpenRouter và đọc `ROUTER_API_KEY`.

## 3. Chạy Local

Yêu cầu Ollama đang chạy và đã có model:

```bash
ollama pull qwen2.5-coder:7b
```

Chạy:

```bash
mvn spring-boot:run
```

Hoặc:

```bash
java -jar target/ai-logistics-incident-reporter-0.0.1-SNAPSHOT.jar
```

Mặc định `spring.profiles.active=local`.

Kiểm tra:

```text
GET http://localhost:8080/api/v1/incident/config
```

Kết quả mong đợi:

```json
{
  "application": "AI Logistics Incident Reporter",
  "activeProfile": "local",
  "provider": "Ollama",
  "model": "qwen2.5-coder:7b"
}
```

## 4. Chạy Cloud

Windows PowerShell:

```powershell
$env:ROUTER_API_KEY="YOUR_OPENROUTER_KEY"
mvn spring-boot:run "-Dspring-boot.run.arguments=--spring.profiles.active=cloud"
```

Hoặc:

```powershell
$env:ROUTER_API_KEY="YOUR_OPENROUTER_KEY"
java -jar target/ai-logistics-incident-reporter-0.0.1-SNAPSHOT.jar --spring.profiles.active=cloud
```

Kiểm tra:

```text
GET http://localhost:8080/api/v1/incident/config
```

Kết quả mong đợi:

```json
{
  "application": "AI Logistics Incident Reporter",
  "activeProfile": "cloud",
  "provider": "OpenRouter",
  "model": "google/gemini-2.5-flash"
}
```

## 5. Cơ chế Profiles

Spring Boot trước tiên đọc `application.properties`. File này đặt:

```properties
spring.profiles.active=local
```

Khi profile `local` được active, Spring Boot nạp thêm `application-local.properties`.
Các property trong profile-specific file được đưa vào Environment và được Spring AI dùng để tạo/cấu hình integration tương ứng.

Khi chạy:

```text
--spring.profiles.active=cloud
```

giá trị này ghi đè profile mặc định, vì vậy Spring Boot nạp `application-cloud.properties` thay cho cấu hình local.

Điểm quan trọng: Java code không chứa `if` để kết nối Ollama/OpenRouter. Việc thay đổi provider/model nằm ở configuration layer. Controller chỉ đọc Environment để hiển thị cấu hình hiện tại.

## 6. Minh chứng console

### Local - mẫu log cần lấy khi chạy thực tế

```text
... Starting AiLogisticsIncidentReporterApplication ...
... The following 1 profile is active: "local"
... Started AiLogisticsIncidentReporterApplication ...

GET /api/v1/incident/config
{
  "activeProfile": "local",
  "provider": "Ollama",
  "model": "qwen2.5-coder:7b"
}
```

### Cloud - mẫu log cần lấy khi chạy thực tế

```text
... Starting AiLogisticsIncidentReporterApplication ...
... The following 1 profile is active: "cloud"
... Started AiLogisticsIncidentReporterApplication ...

GET /api/v1/incident/config
{
  "activeProfile": "cloud",
  "provider": "OpenRouter",
  "model": "google/gemini-2.5-flash"
}
```

> Hai đoạn trên là mẫu minh chứng. Khi nộp bài, cần thay bằng log console thực tế từ máy của bạn và ảnh chụp kết quả endpoint.

## 7. GitHub

```bash
git init
git add .
git commit -m "feat: implement Spring Boot multi-profile hybrid AI"
git branch -M main
git remote add origin https://github.com/<USERNAME>/ai-logistics-incident-reporter.git
git push -u origin main
```

Không commit API key vào GitHub. Nên dùng biến môi trường `ROUTER_API_KEY`.

## 8. Cấu trúc project

```text
ai-logistics-incident-reporter/
├── pom.xml
├── README.md
└── src/
    └── main/
        ├── java/com/example/ailogistics/
        │   ├── AiLogisticsIncidentReporterApplication.java
        │   └── SystemConfigController.java
        └── resources/
            ├── application.properties
            ├── application-local.properties
            └── application-cloud.properties
```
