# Bài 2 - Thiết kế lớp cấu trúc dữ liệu bóc tách phòng thủ

## Kiến trúc được chọn

Chọn **Phương án 2: LLM -> IncidentExtraction Record -> validation/mapping -> IncidentReport Entity -> Database**.

Luồng:

```text
Tin nhắn thô của tài xế
        |
        v
LLM / BeanOutputConverter
        |
        v
IncidentExtraction (Record DTO)
        |
        v
IncidentReportMapper
  - null / blank check
  - kiểm tra severity
  - chuẩn hóa dữ liệu
  - KHÔNG nhận ID từ LLM
        |
        v
IncidentReport (JPA Entity)
        |
        v
Hibernate / Database
```

## Vì sao Phương án 2 tốt hơn?

### 1. Lập trình phòng thủ

LLM là nguồn dữ liệu không đáng tin cậy tuyệt đối. Model có thể trả:
- thiếu field;
- `null`;
- chuỗi rỗng;
- sai enum nghiệp vụ;
- dữ liệu có khoảng trắng;
- hoặc cố tình/ngoài ý muốn đưa ID vào output.

Nếu BeanOutputConverter đổ trực tiếp vào Entity, dữ liệu AI và đối tượng persistence bị trộn vào cùng một lớp.

Với DTO trung gian, có một "biên phòng thủ" rõ ràng:

```text
AI output = untrusted input
        |
        v
DTO
        |
        v
Business validation
        |
        v
Entity
```

Chỉ dữ liệu đã qua validation mới được tạo Entity.

### 2. Đóng gói

`IncidentExtraction` chỉ mô tả dữ liệu mà AI cần bóc tách. Nó không biết:
- database nào;
- table nào;
- ID sinh thế nào;
- Hibernate session;
- cascade;
- lazy loading.

`IncidentReport` chỉ chịu trách nhiệm persistence.

Hai lớp có trách nhiệm riêng, dễ test và dễ thay đổi.

### 3. Ràng buộc JPA/Hibernate

JPA Entity có các đặc điểm kỹ thuật không phù hợp để làm DTO cho LLM:

- Entity cần constructor không tham số để Hibernate khởi tạo. Constructor này nên để `protected` thay vì public để hạn chế việc tạo object sai mục đích.
- `id` dùng `@GeneratedValue`, vì vậy ID phải do database/Hibernate quản lý. Không nên cho LLM cung cấp ID.
- Các field `nullable = false` tạo ra ràng buộc persistence. AI có thể trả null/blank nên phải validate trước khi save.
- Entity có lifecycle/persistence context, khác bản chất với một object dữ liệu thuần túy.
- Entity có thể phát sinh vấn đề nếu sau này thêm relationship, lazy loading, cascade hoặc auditing.

### 4. Record DTO

Record phù hợp vì:
- immutable;
- ít boilerplate;
- thể hiện rõ schema đầu ra;
- không chứa trạng thái persistence;
- phù hợp làm object trung gian cho structured output.

Record không thay thế Entity. Hai loại có mục đích khác nhau.

## So sánh hai phương án

| Tiêu chí | Đổ trực tiếp vào Entity | DTO Record trung gian |
|---|---|---|
| Tách AI khỏi DB | Kém | Tốt |
| Defensive Programming | Kém hơn | Tốt |
| Kiểm tra nghiệp vụ | Dễ bị trộn với persistence | Có boundary rõ |
| ID auto-generated | Dễ bị AI ghi nhầm | Không map ID |
| `nullable=false` | Có nguy cơ lỗi khi save | Validate trước |
| JPA constructor | Bắt buộc | Không cần |
| Đóng gói | Entity bị dùng đa mục đích | Trách nhiệm tách biệt |
| Test | Khó cô lập | Dễ unit test |
| Thay đổi DB | Có thể ảnh hưởng AI schema | Ít ảnh hưởng |
| Thay đổi prompt/LLM | Có thể ảnh hưởng Entity | Chỉ ảnh hưởng DTO/parser |

## Mã nguồn chính

### IncidentExtraction.java

```java
public record IncidentExtraction(
        String driverId,
        String incidentType,
        String description,
        String severity
) {
    public IncidentExtraction {
        driverId = normalize(driverId);
        incidentType = normalize(incidentType);
        description = normalize(description);
        severity = normalize(severity);
    }

    private static String normalize(String value) {
        return value == null ? null : value.trim();
    }
}
```

### IncidentReport.java

Entity có:
- `@Entity`
- `@Table`
- `@Id`
- `@GeneratedValue(strategy = GenerationType.IDENTITY)`
- `@Column(nullable = false)`
- `protected` no-args constructor cho Hibernate.

### IncidentReportMapper.java

Mapper là lớp boundary:
- kiểm tra null;
- kiểm tra blank;
- whitelist severity;
- chuẩn hóa severity;
- không nhận/copy ID từ AI.

## Chạy test

```bash
mvn clean test
```

Kết quả mong đợi:

```text
Tests run: 3, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

## Chạy Spring Boot

```bash
mvn spring-boot:run
```

Ứng dụng dùng H2 in-memory để kiểm tra context/JPA khởi tạo mà không cần cài MySQL.

Log thực tế cần lấy khi nộp:

```text
... Starting AiLogisticsIncidentReporterApplication ...
... No active profile set ...
... HikariPool-1 - Start completed.
... Started AiLogisticsIncidentReporterApplication ...
```

Phần log trên trong README là mẫu. Khi nộp bài, thay bằng log console thực tế của máy.

## GitHub

```bash
git init
git add .
git commit -m "feat: implement defensive incident extraction"
git branch -M main
git remote add origin https://github.com/<USERNAME>/ai-logistics-incident-reporter-bai2.git
git push -u origin main
```

Không commit secret/API key vào repository.
