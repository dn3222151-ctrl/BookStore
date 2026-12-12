package com.example.bookstore.Config;

import com.example.bookstore.Entity.Role;
import com.example.bookstore.Entity.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.HandlerInterceptor;
import com.example.bookstore.Repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final String[] ADMIN_ONLY = {
            "/admin/users/**",
            "/books/add",
            "/books/edit/**",
            "/books/update",
            "/books/delete/**"
    };

    private static final String[] ADMIN_OR_STAFF = {
            "/books/hienthi",
            "/admin/orders/**"
    };

    private final AntPathMatcher matcher = new AntPathMatcher();

    @Autowired
    private UserRepository userRepository;
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        String path = requestPath(request);
        boolean adminOnly = matchesAny(path, ADMIN_ONLY);
        boolean adminOrStaff = matchesAny(path, ADMIN_OR_STAFF);
        if (!adminOnly && !adminOrStaff) {
            return true;
        }

        User user = currentUser(request);
        if (user != null) {
            // Đọc lại từ DB: bị khóa hoặc đổi vai trò khi đang đăng nhập thì có hiệu lực ngay
            User fresh = userRepository.findById(user.getId()).orElse(null);
            if (fresh == null || !fresh.isActive()) {
                HttpSession session = request.getSession(false);
                if (session != null) {
                    session.removeAttribute("currentUser");
                }
                user = null;
            } else {
                request.getSession().setAttribute("currentUser", fresh);
                user = fresh;
            }
        }
        boolean allowed = adminOnly
                ? Role.hasRole(user, Role.ADMIN)
                : Role.hasRole(user, Role.ADMIN, Role.STAFF);
        if (!allowed) {
            response.sendRedirect(request.getContextPath() + "/login");
            return false;
        }
        return true;
    }

    private User currentUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute("currentUser");
        if (value instanceof User user) {
            return user;
        }
        return null;
    }

    private boolean matchesAny(String path, String[] patterns) {
        for (String pattern : patterns) {
            if (matcher.match(pattern, path)) {
                return true;
            }
            if (pattern.endsWith("/**")) {
                String base = pattern.substring(0, pattern.length() - 3);
                if (matcher.match(base, path)) {
                    return true;
                }
            }
        }
        return false;
    }

    private String requestPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        if (uri.length() > 1 && uri.endsWith("/")) {
            uri = uri.substring(0, uri.length() - 1);
        }
        return uri.isEmpty() ? "/" : uri;
    }
}
