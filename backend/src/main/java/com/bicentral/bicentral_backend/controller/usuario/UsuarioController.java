package com.bicentral.bicentral_backend.controller.usuario;

import com.bicentral.bicentral_backend.exception.AutenticacaoException;
import com.bicentral.bicentral_backend.exception.RecursoJaExistenteException;
import com.bicentral.bicentral_backend.model.Usuario;
import com.bicentral.bicentral_backend.repository.UsuarioRepository;
import com.bicentral.bicentral_backend.service.auth.UsuarioService;
import com.bicentral.bicentral_backend.service.admin.AdminService;
import com.bicentral.bicentral_backend.service.admin.ConvidadoService;
import com.bicentral.bicentral_backend.service.ia.UsoIaService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private final UsuarioService usuarioService;
    private final UsuarioRepository usuarioRepository;
    private final UsoIaService usoIaService;
    private final ConvidadoService convidadoService;
    private final AdminService adminService;

    private static final Logger log = LoggerFactory.getLogger(UsuarioController.class);

    // Enquanto o deploy for só pro período de teste, só quem já foi convidado como
    // tester (ver UsoIaService.emailTesterPendente) consegue completar o cadastro —
    // ninguém de fora descobre o link e cria conta sozinho. Desliga isso (via env var
    // no Render, sem precisar mexer em código) quando abrir cadastro pra todo mundo.
    @Value("${app.cadastro-restrito-a-testers:true}")
    private boolean cadastroRestritoATesters;

    public UsuarioController(UsuarioService usuarioService, UsuarioRepository usuarioRepository, UsoIaService usoIaService,
            ConvidadoService convidadoService, AdminService adminService) {
        this.usuarioService = usuarioService;
        this.usuarioRepository = usuarioRepository;
        this.usoIaService = usoIaService;
        this.convidadoService = convidadoService;
        this.adminService = adminService;
    }

    @GetMapping("/convite/{token}")
    public ResponseEntity<?> consultarConvite(@PathVariable String token) {
        return convidadoService.emailDoConvite(token)
                .<ResponseEntity<?>>map(email -> ResponseEntity.ok(Map.of("email", email)))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("mensagem", "Convite inválido ou já utilizado. Peça um novo convite ao administrador.")));
    }

    // Autocomplete do "seu nome no PAT" no cadastro. O endpoint é público, então só responde
    // para quem está num cadastro legítimo (convite válido ou e-mail de tester convidado);
    // fora disso devolve vazio para a lista de nomes de servidores não ficar aberta.
    @GetMapping("/responsaveis-pat")
    public ResponseEntity<List<String>> buscarNomesPat(@RequestParam String busca,
            @RequestParam(required = false) String convite,
            @RequestParam(required = false) String email) {
        boolean conviteValido = convite != null && convidadoService.emailDoConvite(convite).isPresent();
        boolean testerConvidado = email != null && usoIaService.emailTesterPendente(email);
        if ((!conviteValido && !testerConvidado) || busca == null || busca.trim().length() < 3) {
            return ResponseEntity.ok(List.of());
        }
        return ResponseEntity.ok(adminService.buscarNomesPat(busca, 10));
    }

    @PostMapping("/cadastro")
    public ResponseEntity<?> cadastrarUsuario(@Valid @RequestBody Usuario usuario,
            @RequestParam(required = false) String convite,
            @RequestParam(required = false) String nomePat, HttpServletRequest request) {
        try {
            String emailDoConvite = convite == null ? null : convidadoService.emailDoConvite(convite).orElse(null);
            if (convite != null && (emailDoConvite == null || !emailDoConvite.equalsIgnoreCase(usuario.getEmail().trim()))) {
                Map<String, String> invalido = new HashMap<>();
                invalido.put("mensagem", "Convite inválido ou já utilizado. Peça um novo convite ao administrador.");
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(invalido);
            }
            boolean viaConvite = emailDoConvite != null;

            // Convite de convidado e de tester pulam a verificação de e-mail: o link só chegou à caixa de quem foi convidado.
            boolean pularVerificacao = viaConvite || usoIaService.emailTesterPendente(usuario.getEmail());

            if (cadastroRestritoATesters && !pularVerificacao) {
                Map<String, String> bloqueado = new HashMap<>();
                bloqueado.put("mensagem", "Cadastro disponível só por convite durante o período de teste do proIAp. Peça pra um admin te adicionar como tester.");
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(bloqueado);
            }

            Usuario cadastrado = usuarioService.cadastrar(usuario, getSiteURL(request), pularVerificacao);
            usoIaService.promoverPendentesParaTester(cadastrado.getId(), cadastrado.getEmail());
            if (viaConvite) {
                convidadoService.consumirConvite(convite, cadastrado.getId());
            }
            if (nomePat != null && !nomePat.isBlank()) {
                // Falha aqui não derruba o cadastro: o admin ainda pode vincular manualmente.
                try {
                    adminService.registrarPendente(cadastrado.getId(), nomePat);
                } catch (Exception e) {
                    log.warn("Falha ao registrar vínculo pendente do usuário {}", cadastrado.getId(), e);
                }
            }
            Map<String, Object> response = new HashMap<>();
            response.put("mensagem", pularVerificacao
                    ? "Cadastro realizado! Você já pode entrar."
                    : "Cadastro realizado com sucesso! Verifique seu e-mail para ativar sua conta.");
            // Conta já habilitada: o front faz o login em seguida e leva direto pro agente.
            response.put("acessoDireto", pularVerificacao);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        } catch (RecursoJaExistenteException e) {
            Map<String, String> response = new HashMap<>();
            response.put("mensagem", e.getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT).body(response);
        } catch (Exception e) {
            Map<String, String> response = new HashMap<>();
            response.put("mensagem", "Erro ao processar cadastro. Tente novamente.");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
    }

    public record EsqueciSenhaRequest(String email) {}

    @PostMapping("/esqueci-senha")
    public ResponseEntity<?> esqueciSenha(@RequestBody EsqueciSenhaRequest requisicao, HttpServletRequest request) {
        Map<String, String> response = new HashMap<>();
        response.put("mensagem", "Se esse e-mail tiver uma conta no BICentral, você vai receber um link de redefinição em instantes.");

        if (requisicao.email() == null || requisicao.email().isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }

        usuarioService.solicitarRedefinicaoSenha(requisicao.email(), getSiteURL(request));
        return ResponseEntity.ok(response);
    }

    public record RedefinirSenhaRequest(String token, String novaSenha) {}

    @PostMapping("/redefinir-senha")
    public ResponseEntity<?> redefinirSenha(@RequestBody RedefinirSenhaRequest requisicao) {
        usuarioService.redefinirSenha(requisicao.token(), requisicao.novaSenha());
        Map<String, String> response = new HashMap<>();
        response.put("mensagem", "Senha redefinida com sucesso! Você já pode entrar com a nova senha.");
        return ResponseEntity.ok(response);
    }

    @GetMapping("/verify")
    public ResponseEntity<?> verifyUser(@RequestParam("code") String code) {
        if (usuarioService.verify(code)) {
            return ResponseEntity.ok("verify_success");
        } else {
            return ResponseEntity.badRequest().body("verify_fail");
        }
    }

    private String getSiteURL(HttpServletRequest request) {
        String siteURL = request.getRequestURL().toString();
        return siteURL.replace(request.getServletPath(), "");
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest loginRequest) {
        try {
            String token = usuarioService.login(loginRequest.getEmail(), loginRequest.getPassword());

            Usuario usuario = usuarioRepository.findByEmail(loginRequest.getEmail().trim().toLowerCase())
                    .orElseThrow(() -> new RuntimeException("Erro ao recuperar dados do usuário."));

            Map<String, Object> response = new HashMap<>();
            if (convidadoService.acessoExpirado(usuario.getId())) {
                return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("mensagem", "O prazo do acesso como convidado terminou."));
            }
            response.put("token", token);
            response.put("username", usuario.getNomeExibicao());
            response.put("id", usuario.getId().toString());
            // Tester e convidado caem direto no agente em vez da Home após o login (ver LoginComponent).
            response.put("tester", usoIaService.ehTester(usuario.getId()));
            response.put("convidado", convidadoService.ehConvidado(usuario.getId()));
            return ResponseEntity.ok(response);

        } catch (AutenticacaoException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Erro interno no servidor: " + e.getMessage());
        }
    }

    public static class LoginRequest {
        private String email;
        private String password;

        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
    }
}
