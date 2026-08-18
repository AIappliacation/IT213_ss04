# Bài 3 - Tối ưu & Refactor mã nguồn ETL phòng thủ

## 1. Mục tiêu

Refactor ETL service theo 4 nguyên tắc:

1. Làm sạch Markdown code block trước khi parse JSON.
2. Validate thủ công dữ liệu AI trước khi tạo JPA Entity.
3. Dùng `@Transactional(rollbackFor = Exception.class)` để kiểm soát rollback.
4. Dùng SLF4J để ghi log theo từng bước của ETL.

Spring AI `BeanOutputConverter` sử dụng schema sinh từ Java type để hướng dẫn model và deserialize output. Tuy nhiên schema/format instruction là một cơ chế định dạng, không phải business validation. Vì vậy dữ liệu vẫn phải được kiểm tra trước khi ghi Database.

## 2. Luồng ETL sau refactor

```text
rawMessage
    |
    v
log nhận message
    |
    v
BeanOutputConverter + format instructions
    |
    v
ChatModel.call()
    |
    v
AI raw response
    |
    v
cleanAiResponse()
    |
    |  remove ```json ... ```
    v
BeanOutputConverter.convert()
    |
    v
IncidentExtraction
    |
    v
Defensive Validation
    |--- orderCode != null/blank
    |--- licensePlate đúng regex
    |--- incidentType != blank
    |--- urgency thuộc LOW/MEDIUM/HIGH/CRITICAL
    |
    v
IncidentReport
    |
    v
repository.save()
    |
    v
COMMIT
```

Nếu bất kỳ bước nào ném `RuntimeException` hoặc `Exception`, transaction bị rollback.

## 3. Tại sao phải validate dù có JSON Schema/Format Instructions?

### JSON Schema/Format Instructions không phải business validation

`BeanOutputConverter` có nhiệm vụ hướng dẫn model tạo output theo schema và chuyển JSON thành Java object. Nó giúp giải quyết câu hỏi:

> "JSON có đúng cấu trúc mà Java type mong đợi không?"

Nhưng nghiệp vụ cần trả lời:

> "Dữ liệu này có được phép lưu vào hệ thống không?"

Ví dụ:

```json
{
  "orderCode": null,
  "licensePlate": "51A-123.45",
  "incidentType": "ACCIDENT",
  "urgency": "HIGH"
}
```

JSON hoàn toàn có thể parse thành `IncidentExtraction`, nhưng `orderCode = null` lại vi phạm business/database rule.

Một ví dụ khác:

```json
{
  "orderCode": "ORD-001",
  "licensePlate": "ABC",
  "incidentType": "ACCIDENT",
  "urgency": "HIGH"
}
```

JSON hợp lệ về cú pháp nhưng `ABC` không phải format biển số mà hệ thống cho phép.

Hoặc:

```json
{
  "orderCode": "ORD-001",
  "licensePlate": "51A-123.45",
  "incidentType": "ACCIDENT",
  "urgency": "URGENT"
}
```

`URGENT` có thể là một chuỗi hợp lệ nhưng không thuộc enum nghiệp vụ.

Do đó:

```text
Format validation
        !=
Business validation
```

## 4. Markdown cleaner

LLM đôi khi trả:

```text
```json
{
  "orderCode": "ORD-001"
}
```
```

`cleanAiResponse()` sử dụng regex:

```java
(?is)^\s*```(?:json)?\s*(.*?)\s*```\s*$
```

để lấy phần JSON thật trước khi gọi:

```java
converter.convert(cleanedJson);
```

## 5. Defensive Validation

Service kiểm tra:

### orderCode

Không được `null`, rỗng hoặc blank.

### licensePlate

Được normalize thành uppercase và kiểm tra regex.

Ví dụ:

```text
51A-123.45
59X1-123.45
61C-1234.56
```

### urgency

Chỉ chấp nhận:

```text
LOW
MEDIUM
HIGH
CRITICAL
```

## 6. Transaction

Service dùng:

```java
@Transactional(rollbackFor = Exception.class)
```

Ý nghĩa:

```text
AI parse
   ↓
Validation
   ↓
Mapping
   ↓
DB save
   ↓
Nếu lỗi → rollback transaction
```

Không để trạng thái "nửa thành công": nếu nghiệp vụ hoặc DB thất bại, thay đổi persistence trong transaction bị rollback.

## 7. Logging

Các mốc log:

```text
ETL START
ETL AI PARSE SUCCESS
ETL DB SAVE SUCCESS
ETL FAILED - transaction will rollback
```

Log lỗi dùng exception object:

```java
log.error(
    "ETL FAILED - transaction will rollback - messagePreview={}, reason={}",
    messagePreview,
    ex.getMessage(),
    ex
);
```

Không log toàn bộ nội dung tin nhắn nếu dữ liệu có thể chứa thông tin nhạy cảm; project chỉ log preview giới hạn.

## 8. Chạy minh chứng

```bash
mvn clean test
```

Test tích hợp có H2 database và mock `ChatModel`, nhưng chạy qua Spring context và `IncidentETLService` thật.

### Case thành công

AI mock trả Markdown:

```text
```json
{
  "orderCode": "ORD-2026-001",
  "licensePlate": "51A-123.45",
  "incidentType": "ACCIDENT",
  "urgency": "HIGH"
}
```
```

Service phải:
- bỏ Markdown;
- parse JSON;
- validate;
- save Entity;
- commit.

### Case rollback

AI mock trả:

```json
{
  "orderCode": null,
  "licensePlate": "51A-123.45",
  "incidentType": "ACCIDENT",
  "urgency": "HIGH"
}
```

Service phải:
- parse được JSON;
- phát hiện `orderCode` null;
- throw `IllegalArgumentException`;
- transaction rollback;
- Database không có record.

## 9. Log minh chứng mẫu

Khi chạy test, log có thể có dạng:

```text
INFO  IncidentETLService : ETL START - received incident message: Tài xế báo xe va chạm, mã đơn ORD-2026-001.
INFO  IncidentETLService : ETL AI PARSE SUCCESS - orderCode=ORD-2026-001, licensePlate=51A-123.45, urgency=HIGH
INFO  IncidentETLService : ETL DB SAVE SUCCESS - id=1, orderCode=ORD-2026-001
```

Case lỗi:

```text
INFO  IncidentETLService : ETL START - received incident message: Tin nhắn thiếu mã đơn.
INFO  IncidentETLService : ETL AI PARSE SUCCESS - orderCode=null, licensePlate=51A-123.45, urgency=HIGH
ERROR IncidentETLService : ETL FAILED - transaction will rollback - messagePreview=Tin nhắn thiếu mã đơn., reason=orderCode must not be null or blank
```

Đây là mẫu log. Khi nộp, dùng log thực tế từ `mvn clean test`.

## 10. GitHub

```bash
git init
git add .
git commit -m "refactor: implement defensive incident ETL"
git branch -M main
git remote add origin https://github.com/<USERNAME>/ai-logistics-incident-reporter-bai3.git
git push -u origin main
```

Không commit API key hoặc secret.

## 11. Cấu trúc project

```text
ai-logistics-incident-reporter-bai3/
├── pom.xml
├── README.md
└── src/
    ├── main/
    │   ├── java/com/example/ailogistics/incident/
    │   │   ├── AiLogisticsIncidentReporterApplication.java
    │   │   ├── IncidentETLService.java
    │   │   ├── IncidentExtraction.java
    │   │   ├── IncidentReport.java
    │   │   ├── IncidentRepository.java
    │   │   └── Urgency.java
    │   └── resources/
    │       └── application.properties
    └── test/
        └── java/com/example/ailogistics/incident/
            └── IncidentETLServiceIntegrationTest.java
```
