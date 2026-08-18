package com.example.ailogistics.incident;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class IncidentETLService {

    private static final Logger log =
            LoggerFactory.getLogger(IncidentETLService.class);

    private static final Pattern MARKDOWN_JSON_BLOCK =
            Pattern.compile("(?is)^\\s*```(?:json)?\\s*(.*?)\\s*```\\s*$");

    /*
     * Example accepted forms:
     * 51A-123.45
     * 59X1-123.45
     * 61C-1234.56
     *
     * The regex is intentionally strict enough to reject arbitrary text,
     * but broad enough for common Vietnamese plate representations.
     */
    private static final Pattern LICENSE_PLATE =
            Pattern.compile("^\\d{2}[A-Z]{1,2}\\d?-\\d{3,5}\\.\\d{2}$");

    private final ChatModel chatModel;
    private final IncidentRepository repository;

    public IncidentETLService(
            ChatModel chatModel,
            IncidentRepository repository
    ) {
        this.chatModel = chatModel;
        this.repository = repository;
    }

    @Transactional(rollbackFor = Exception.class)
    public IncidentReport processReport(String rawMessage) {
        if (rawMessage == null || rawMessage.isBlank()) {
            throw new IllegalArgumentException("rawMessage must not be blank");
        }

        String messagePreview = abbreviate(rawMessage, 120);
        log.info("ETL START - received incident message: {}", messagePreview);

        try {
            BeanOutputConverter<IncidentExtraction> converter =
                    new BeanOutputConverter<>(IncidentExtraction.class);

            String promptText = """
                    Phân tích tin nhắn sự cố của tài xế bên dưới.
                    Chỉ trả về JSON theo đúng format instructions.
                    Không thêm giải thích, không thêm Markdown.

                    Tin nhắn:
                    %s

                    Format:
                    %s
                    """.formatted(rawMessage, converter.getFormat());

            String aiResponse = chatModel
                    .call(new Prompt(promptText))
                    .getResult()
                    .getOutput()
                    .getText();

            String cleanedJson = cleanAiResponse(aiResponse);
            IncidentExtraction dto = converter.convert(cleanedJson);

            log.info(
                    "ETL AI PARSE SUCCESS - orderCode={}, licensePlate={}, urgency={}",
                    dto.orderCode(),
                    dto.licensePlate(),
                    dto.urgency()
            );

            validate(dto);

            IncidentReport entity = new IncidentReport(
                    dto.orderCode().trim(),
                    normalizeLicensePlate(dto.licensePlate()),
                    dto.incidentType().trim(),
                    Urgency.valueOf(dto.urgency().trim().toUpperCase(Locale.ROOT))
            );

            IncidentReport saved = repository.save(entity);

            log.info(
                    "ETL DB SAVE SUCCESS - id={}, orderCode={}",
                    saved.getId(),
                    saved.getOrderCode()
            );

            return saved;

        } catch (RuntimeException ex) {
            log.error(
                    "ETL FAILED - transaction will rollback - messagePreview={}, reason={}",
                    messagePreview,
                    ex.getMessage(),
                    ex
            );
            throw ex;
        }
    }

    /**
     * Removes a surrounding Markdown JSON code fence.
     *
     * Examples:
     * ```json
     * {"orderCode":"ORD-001"}
     * ```
     *
     * becomes:
     * {"orderCode":"ORD-001"}
     */
    static String cleanAiResponse(String response) {
        if (response == null || response.isBlank()) {
            throw new IllegalArgumentException("AI response is empty");
        }

        String trimmed = response.trim();
        var matcher = MARKDOWN_JSON_BLOCK.matcher(trimmed);

        if (matcher.matches()) {
            return matcher.group(1).trim();
        }

        return trimmed;
    }

    private static void validate(IncidentExtraction dto) {
        if (dto == null) {
            throw new IllegalArgumentException("AI extraction must not be null");
        }

        requireNotBlank(dto.orderCode(), "orderCode");
        requireNotBlank(dto.licensePlate(), "licensePlate");
        requireNotBlank(dto.incidentType(), "incidentType");
        requireNotBlank(dto.urgency(), "urgency");

        String normalizedPlate = normalizeLicensePlate(dto.licensePlate());

        if (!LICENSE_PLATE.matcher(normalizedPlate).matches()) {
            throw new IllegalArgumentException(
                    "Invalid Vietnamese license plate format: "
                            + dto.licensePlate()
            );
        }

        try {
            Urgency.valueOf(dto.urgency().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "Invalid urgency. Allowed values: LOW, MEDIUM, HIGH, CRITICAL. "
                            + "Received: " + dto.urgency(),
                    ex
            );
        }
    }

    private static String normalizeLicensePlate(String plate) {
        return plate
                .trim()
                .toUpperCase(Locale.ROOT)
                .replaceAll("\\s+", "");
    }

    private static void requireNotBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    field + " must not be null or blank"
            );
        }
    }

    private static String abbreviate(String value, int maxLength) {
        String normalized = value.replaceAll("\\s+", " ").trim();
        return normalized.length() <= maxLength
                ? normalized
                : normalized.substring(0, maxLength) + "...";
    }
}
