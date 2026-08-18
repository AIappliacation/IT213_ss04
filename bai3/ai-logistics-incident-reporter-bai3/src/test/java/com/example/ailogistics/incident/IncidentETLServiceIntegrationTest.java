package com.example.ailogistics.incident;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.generation.Generation;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest
class IncidentETLServiceIntegrationTest {

    @Autowired
    private IncidentETLService service;

    @Autowired
    private IncidentRepository repository;

    @MockBean
    private ChatModel chatModel;

    @Test
    void shouldCleanMarkdownValidateAndPersist() {
        when(chatModel.call(any())).thenReturn(
                responseOf("""
                        ```json
                        {
                          "orderCode": "ORD-2026-001",
                          "licensePlate": "51A-123.45",
                          "incidentType": "ACCIDENT",
                          "urgency": "HIGH"
                        }
                        ```
                        """)
        );

        IncidentReport result = service.processReport(
                "Tài xế báo xe va chạm, mã đơn ORD-2026-001."
        );

        assertNotNull(result.getId());
        assertEquals("ORD-2026-001", result.getOrderCode());
        assertEquals("51A-123.45", result.getLicensePlate());
        assertEquals(Urgency.HIGH, result.getUrgency());
        assertEquals(1, repository.count());
    }

    @Test
    void shouldRollbackWhenRequiredFieldIsMissing() {
        when(chatModel.call(any())).thenReturn(
                responseOf("""
                        ```json
                        {
                          "orderCode": null,
                          "licensePlate": "51A-123.45",
                          "incidentType": "ACCIDENT",
                          "urgency": "HIGH"
                        }
                        ```
                        """)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.processReport("Tin nhắn thiếu mã đơn.")
        );

        assertEquals(0, repository.count());
    }

    @Test
    void shouldRejectInvalidLicensePlate() {
        when(chatModel.call(any())).thenReturn(
                responseOf("""
                        {"orderCode":"ORD-003",
                         "licensePlate":"INVALID",
                         "incidentType":"ACCIDENT",
                         "urgency":"HIGH"}
                        """)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> service.processReport("Biển số không hợp lệ.")
        );

        assertEquals(0, repository.count());
    }

    private static ChatResponse responseOf(String content) {
        ChatResponse response = mock(ChatResponse.class);
        Generation generation = mock(Generation.class);
        AssistantMessage message = mock(AssistantMessage.class);

        when(response.getResult()).thenReturn(generation);
        when(generation.getOutput()).thenReturn(message);
        when(message.getText()).thenReturn(content);

        return response;
    }
}
