package com.enterprise.iam.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;


public final class ClientInfo {

    private ClientInfo() {
    }

    private static HttpServletRequest request() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    public static String ip() {
        HttpServletRequest request = request();
        return request == null ? null : ip(request);
    }

    public static String ip(HttpServletRequest request) {
        return truncate(request.getRemoteAddr(), 64);
    }

    public static String userAgent() {
        HttpServletRequest request = request();
        return request == null ? null : truncate(request.getHeader("User-Agent"), 255);
    }

    public static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
