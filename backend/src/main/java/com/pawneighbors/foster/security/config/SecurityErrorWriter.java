package com.pawneighbors.foster.security.config;

import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.web.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class SecurityErrorWriter {
    private final ObjectMapper json;

    public SecurityErrorWriter(ObjectMapper json) {
        this.json = json;
    }

    public void write(HttpServletResponse response, ErrorCode error) throws IOException {
        response.setStatus(error.status().value());
        response.setContentType("application/json");
        if (error == ErrorCode.UNAUTHENTICATED) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        json.writeValue(response.getOutputStream(), ApiResponse.error(error.name(), error.message()));
    }
}
