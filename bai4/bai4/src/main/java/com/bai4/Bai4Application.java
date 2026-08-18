package com.bai4;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point của ứng dụng Bai4 - Incident Stream API
 *
 * Spring Boot sẽ tự động scan toàn bộ package com.bai4 và các sub-package,
 * bao gồm com.bai4.controller nơi IncidentStreamController được định nghĩa.
 *
 * Ứng dụng sử dụng Spring WebFlux (reactive) thay vì Spring MVC (servlet-based)
 * để hỗ trợ streaming SSE mà không block thread.
 */
@SpringBootApplication
public class Bai4Application {

    public static void main(String[] args) {
        SpringApplication.run(Bai4Application.class, args);
    }

}
