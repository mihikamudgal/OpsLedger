package com.opsledger.opsledger.dto;
import java.util.List;

public record PolicyResponse(
        String answer,
        List<String> citations,
        String status
) {
}

