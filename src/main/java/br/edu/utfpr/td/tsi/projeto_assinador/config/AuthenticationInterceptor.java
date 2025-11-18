package br.edu.utfpr.td.tsi.projeto_assinador.config;

import java.util.List;
import java.util.Set;

import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;

/**
 * Interceptor to check if user is authenticated before accessing protected resources.
 * Redirects to login page if user is not authenticated.
 */
@Slf4j
@Component
public class AuthenticationInterceptor implements HandlerInterceptor {

    private static final Set<String> PUBLIC_ENDPOINTS = Set.of(
        "/login",
        "/register",
        "/verify-email",
        "/validate-2fa"
    );

    private static final List<String> PUBLIC_PREFIXES = List.of(
        "/css/",
        "/js/",
        "/images/"
    );

    @Override
    public boolean preHandle(@NonNull HttpServletRequest request,@NonNull HttpServletResponse response,@NonNull Object handler) throws Exception {
        String requestURI = request.getRequestURI();
        
        // Allow access to public resources
        if (PUBLIC_ENDPOINTS.contains(requestURI) ||
            PUBLIC_PREFIXES.stream().anyMatch(requestURI::startsWith)) {
            return true;
        }
        
        // Check if user is authenticated
        HttpSession session = request.getSession(false);
        if (session != null && session.getAttribute("loggedUser") != null) {
            return true;
        }
        
        // User is not authenticated, redirect to login
        log.info("Usuário não autenticado tentando acessar: {}", requestURI);
        response.sendRedirect("/login");
        return false;
    }
}
