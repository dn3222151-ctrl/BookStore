package com.example.bookstore.Request;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.validation.BindingResult;

public final class FormRules {
    public static final String NAME = "\\p{L}[\\p{L}\\p{M}]*(?:[ '\\u2019.-]\\p{L}[\\p{L}\\p{M}]*)*";
    public static final String PHONE = "(?:0|\\+84)(?:3[2-9]|5[25689]|7[06-9]|8[1-9]|9[0-9])[0-9]{7}";
    public static final int SHIPPING_LIMIT = 255;

    private FormRules() {}

    public static boolean safeImageUrl(String value) {
        if (value == null || value.isBlank()) return true;
        try {
            URI uri = URI.create(value.trim());
            return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getRawUserInfo() == null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static Map<String, String> errors(BindingResult result) {
        Map<String, String> fields = new LinkedHashMap<>();
        result.getFieldErrors().forEach(error -> fields.putIfAbsent(error.getField(),
                error.isBindingFailure() ? "Giá trị sai định dạng hoặc vượt giới hạn." : error.getDefaultMessage()));
        return fields;
    }
}

