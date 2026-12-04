package com.bicentral.bicentral_backend.security;

import com.bicentral.bicentral_backend.model.Usuario;
import com.bicentral.bicentral_backend.repository.UsuarioRepository;
import com.bicentral.bicentral_backend.service.auth.JwtService;
import com.bicentral.bicentral_backend.service.admin.ConvidadoService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.lang.NonNull;

import java.io.IOException;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private final JwtService jwtService;
    private final UsuarioRepository usuarioRepository;
    private final ConvidadoService convidadoService;

    public JwtAuthenticationFilter(JwtService jwtService, UsuarioRepository usuarioRepository, ConvidadoService convidadoService) {
        this.jwtService = jwtService;
        this.usuarioRepository = usuarioRepository;
        this.convidadoService = convidadoService;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        /*if (SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }*/

        String token = authHeader.substring(7);

        try {
            String email = jwtService.extractUsername(token);

            Usuario usuario = usuarioRepository.findByEmail(email).orElse(null);
            if (usuario == null) {
                logger.warn("Usuário não encontrado para o e-mail: {}", email);
                filterChain.doFilter(request, response);
                return;
            }

            if (jwtService.isTokenValid(token, usuario) && usuario.isEnabled() && !convidadoService.acessoExpirado(usuario.getId())) {
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(usuario, null, usuario.getAuthorities());

                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            } else {
                logger.warn("Token inválido ou usuário desabilitado para: {}", email);
            }
        } catch (Exception e) {
            logger.error("Erro na autenticação JWT: ", e);
        }

        filterChain.doFilter(request, response);
    }
}
