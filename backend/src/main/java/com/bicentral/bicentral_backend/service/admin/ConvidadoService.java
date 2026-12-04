package com.bicentral.bicentral_backend.service.admin;

import com.bicentral.bicentral_backend.service.auth.EmailService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// Convidado = usuário de fora da PROAP: só vê responsáveis dos departamentos que gerencia.
@Service
public class ConvidadoService {

    public record ConvidadoDTO(Long usuarioId, String nome, String email, OffsetDateTime criadoEm, boolean pendente,
            Double gasto, Double limite, OffsetDateTime expiraEm, boolean expirado) {}
    public record SolicitacaoDTO(String email, String nome, String justificativa, OffsetDateTime criadoEm) {}

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final JdbcTemplate jdbcTemplate;
    private final EmailService emailService;
    private final AdminService adminService;

    @Value("${app.frontend-base-url:}")
    private String frontendBaseUrl;

    public ConvidadoService(JdbcTemplate jdbcTemplate, EmailService emailService, AdminService adminService) {
        this.jdbcTemplate = jdbcTemplate;
        this.emailService = emailService;
        this.adminService = adminService;
        garantirTabelas();
    }

    private void garantirTabelas() {
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS usuarios_convidados (
                usuario_id BIGINT PRIMARY KEY,
                criado_em TIMESTAMPTZ NOT NULL DEFAULT NOW()
            )
            """);
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS convidados_pendentes (
                email TEXT PRIMARY KEY,
                criado_em TIMESTAMPTZ NOT NULL DEFAULT NOW()
            )
            """);
        jdbcTemplate.execute("ALTER TABLE convidados_pendentes ADD COLUMN IF NOT EXISTS token TEXT");
        jdbcTemplate.execute("CREATE UNIQUE INDEX IF NOT EXISTS convidados_pendentes_token_key ON convidados_pendentes (token)");
        jdbcTemplate.execute("ALTER TABLE usuarios_convidados ADD COLUMN IF NOT EXISTS limite_dolares NUMERIC(10,2) NOT NULL DEFAULT 0.25");
        jdbcTemplate.execute("ALTER TABLE usuarios_convidados ADD COLUMN IF NOT EXISTS expira_em TIMESTAMPTZ");
        jdbcTemplate.execute("ALTER TABLE convidados_pendentes ADD COLUMN IF NOT EXISTS limite_dolares NUMERIC(10,2) NOT NULL DEFAULT 0.25");
        jdbcTemplate.execute("ALTER TABLE convidados_pendentes ADD COLUMN IF NOT EXISTS expira_em TIMESTAMPTZ");
        jdbcTemplate.update("UPDATE usuarios_convidados SET expira_em=NOW() + INTERVAL '14 days' WHERE expira_em IS NULL");
        jdbcTemplate.update("UPDATE convidados_pendentes SET expira_em=NOW() + INTERVAL '14 days' WHERE expira_em IS NULL");
        jdbcTemplate.execute("""
            CREATE TABLE IF NOT EXISTS solicitacoes_convidado (
                email TEXT PRIMARY KEY, nome TEXT NOT NULL, justificativa TEXT NOT NULL,
                criado_em TIMESTAMPTZ NOT NULL DEFAULT NOW()
            )
            """);
    }

    public boolean ehConvidado(Long usuarioId) {
        if (usuarioId == null) {
            return false;
        }
        Integer total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM usuarios_convidados WHERE usuario_id = ?", Integer.class, usuarioId);
        return total != null && total > 0;
    }

    // O link do convite carrega um token, não o e-mail: quem recebe não consegue trocar o e-mail
    // na URL, e só quem abriu o e-mail convidado tem o token (por isso não precisa verificar o e-mail).
    public boolean acessoExpirado(Long usuarioId) {
        if (usuarioId == null) return false;
        Integer total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM usuarios_convidados WHERE usuario_id=? AND expira_em IS NOT NULL AND expira_em<=NOW()", Integer.class, usuarioId);
        return total != null && total > 0;
    }

    public Optional<String> emailDoConvite(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        List<String> emails = jdbcTemplate.queryForList(
                "SELECT email FROM convidados_pendentes WHERE token = ? AND (expira_em IS NULL OR expira_em > NOW())", String.class, token.trim());
        return emails.stream().findFirst();
    }

    public boolean podeVerPessoas(Long usuarioId, String departamento) {
        if (usuarioId == null) {
            return false;
        }
        if (!ehConvidado(usuarioId) || adminService.isAdmin(usuarioId)) {
            return true;
        }
        if (departamento == null || departamento.isBlank()) {
            return false;
        }
        Integer total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM gerentes_departamento WHERE usuario_id = ? AND LOWER(departamento) = LOWER(?)",
                Integer.class, usuarioId, departamento.trim());
        return total != null && total > 0;
    }

    // null = sem restrição (admin ou não convidado); lista vazia = convidado sem departamento atribuído.
    public List<String> departamentosComPessoasVisiveis(Long usuarioId) {
        if (usuarioId == null) {
            return List.of();
        }
        if (!ehConvidado(usuarioId) || adminService.isAdmin(usuarioId)) {
            return null;
        }
        return jdbcTemplate.queryForList(
                "SELECT LOWER(departamento) FROM gerentes_departamento WHERE usuario_id = ?", String.class, usuarioId);
    }

    public List<ConvidadoDTO> listar() {
        return jdbcTemplate.query("""
            SELECT c.usuario_id, u.username AS nome, u.email,
                   c.criado_em, false AS pendente, c.limite_dolares AS limite,
                   c.expira_em, (c.expira_em IS NOT NULL AND c.expira_em <= NOW()) AS expirado,
                   COALESCE((SELECT SUM(l.custo_estimado) FROM interacao_ia_log l WHERE l.usuario_id=c.usuario_id),0)::double precision AS gasto
            FROM usuarios_convidados c LEFT JOIN usuario u ON u.id=c.usuario_id
            UNION ALL
            SELECT NULL::bigint, NULL::text, p.email, p.criado_em, true, p.limite_dolares,
                   p.expira_em, (p.expira_em IS NOT NULL AND p.expira_em <= NOW()), 0::double precision
            FROM convidados_pendentes p ORDER BY pendente, nome NULLS LAST, email
            """, (rs, rowNum) -> new ConvidadoDTO(
                (Long) rs.getObject("usuario_id"),
                rs.getString("nome"),
                rs.getString("email"),
                rs.getObject("criado_em", OffsetDateTime.class),
                rs.getBoolean("pendente"), rs.getDouble("gasto"), rs.getDouble("limite"),
                rs.getObject("expira_em", OffsetDateTime.class), rs.getBoolean("expirado")));
    }

    public List<SolicitacaoDTO> listarSolicitacoes() {
        return jdbcTemplate.query("SELECT email,nome,justificativa,criado_em FROM solicitacoes_convidado ORDER BY criado_em",
                (rs, n) -> new SolicitacaoDTO(rs.getString("email"), rs.getString("nome"), rs.getString("justificativa"), rs.getObject("criado_em", OffsetDateTime.class)));
    }

    public void solicitar(String email, String nome, String justificativa) {
        if (email == null || !email.matches("(?i)^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$") || nome == null || nome.isBlank()
                || justificativa == null || justificativa.isBlank() || justificativa.length() > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe nome, e-mail válido e motivo da solicitação (até 1000 caracteres).");
        }
        jdbcTemplate.update("INSERT INTO solicitacoes_convidado(email,nome,justificativa,criado_em) VALUES(LOWER(?),?,?,NOW()) ON CONFLICT(email) DO UPDATE SET nome=EXCLUDED.nome, justificativa=EXCLUDED.justificativa, criado_em=NOW()",
                email.trim(), nome.trim(), justificativa.trim());
    }

    @Transactional
    public void aprovarSolicitacao(String email, Double limite, Integer dias) {
        if (limite == null || limite <= 0 || limite > 100 || dias == null || dias < 1 || dias > 365) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Defina um limite entre US$ 0,01 e US$ 100 e prazo entre 1 e 365 dias.");
        }
        String normalized = email.trim().toLowerCase();
        jdbcTemplate.update("DELETE FROM solicitacoes_convidado WHERE email=?", normalized);
        Map<String,Object> usuario;
        try { usuario = jdbcTemplate.queryForMap("SELECT id,username FROM usuario WHERE LOWER(email)=LOWER(?)", normalized); }
        catch (EmptyResultDataAccessException e) { usuario = null; }
        OffsetDateTime expiry = OffsetDateTime.now().plusDays(dias);
        if (usuario == null) {
            String token=gerarToken();
            jdbcTemplate.update("INSERT INTO convidados_pendentes(email,token,limite_dolares,expira_em) VALUES(LOWER(?),?,?,?) ON CONFLICT(email) DO UPDATE SET token=EXCLUDED.token, criado_em=NOW(), limite_dolares=EXCLUDED.limite_dolares, expira_em=EXCLUDED.expira_em", normalized,token,limite,expiry);
            emailService.sendConvidadoEmailAsync(normalized,null,linkCadastro(token));
        } else {
            Long id=((Number)usuario.get("id")).longValue();
            jdbcTemplate.update("INSERT INTO usuarios_convidados(usuario_id,limite_dolares,expira_em) VALUES(?,?,?) ON CONFLICT(usuario_id) DO UPDATE SET limite_dolares=EXCLUDED.limite_dolares,expira_em=EXCLUDED.expira_em",id,limite,expiry);
            emailService.sendConvidadoEmailAsync(normalized,(String)usuario.get("username"),linkBase()+"/agente");
        }
    }

    @Transactional
    public boolean adicionar(String email) {
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Informe o e-mail da pessoa");
        }
        String emailNormalizado = email.trim();
        Map<String, Object> usuario;
        try {
            usuario = jdbcTemplate.queryForMap(
                    "SELECT id, username FROM usuario WHERE LOWER(email) = LOWER(?)", emailNormalizado);
        } catch (EmptyResultDataAccessException e) {
            usuario = null;
        }

        if (usuario == null) {
            String token = gerarToken();
            jdbcTemplate.update(
                    "INSERT INTO convidados_pendentes (email, token, limite_dolares, expira_em) VALUES (LOWER(?), ?, 0.25, NOW() + INTERVAL '14 days') "
                            + "ON CONFLICT (email) DO UPDATE SET token = EXCLUDED.token, criado_em = NOW(), limite_dolares=0.25, expira_em=NOW() + INTERVAL '14 days'",
                    emailNormalizado, token);
            emailService.sendConvidadoEmailAsync(emailNormalizado, null, linkCadastro(token));
            return false;
        }

        Long usuarioId = ((Number) usuario.get("id")).longValue();
        jdbcTemplate.update(
                "INSERT INTO usuarios_convidados (usuario_id,limite_dolares,expira_em) VALUES (?,0.25,NOW() + INTERVAL '14 days') ON CONFLICT (usuario_id) DO UPDATE SET limite_dolares=0.25, expira_em=NOW() + INTERVAL '14 days'", usuarioId);
        jdbcTemplate.update("DELETE FROM convidados_pendentes WHERE LOWER(email) = LOWER(?)", emailNormalizado);
        emailService.sendConvidadoEmailAsync(emailNormalizado, (String) usuario.get("username"), linkBase() + "/agente");
        return true;
    }

    @Transactional
    public void consumirConvite(String token, Long usuarioId) {
        if (token == null || usuarioId == null) {
            return;
        }
        List<Map<String,Object>> dados = jdbcTemplate.queryForList("SELECT limite_dolares,expira_em FROM convidados_pendentes WHERE token=?", token.trim());
        if (dados.isEmpty()) return;
        Map<String,Object> convite = dados.get(0);
        jdbcTemplate.update("INSERT INTO usuarios_convidados (usuario_id,limite_dolares,expira_em) VALUES (?,?,?) ON CONFLICT(usuario_id) DO NOTHING",
                usuarioId, convite.get("limite_dolares"), convite.get("expira_em"));
        jdbcTemplate.update("DELETE FROM convidados_pendentes WHERE token=?", token.trim());
    }

    @Transactional
    public void remover(Long usuarioId) {
        if (adminService.isAdmin(usuarioId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Remova o perfil de administrador antes de desativar esta conta.");
        }
        int contasRevogadas = jdbcTemplate.update("""
            UPDATE usuario
            SET enabled = FALSE
            WHERE id = ?
              AND EXISTS (SELECT 1 FROM usuarios_convidados c WHERE c.usuario_id = ?)
            """, usuarioId, usuarioId);
        if (contasRevogadas == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Convidado não encontrado.");
        }
        // Primeiro desabilita a conta, então os JWTs existentes deixam de autenticar
        // no JwtAuthenticationFilter. Depois remove o vínculo para ela sair da gestão.
        jdbcTemplate.update("DELETE FROM usuarios_convidados WHERE usuario_id = ?", usuarioId);
    }

    @Transactional
    public void removerPendente(String email) {
        if (email == null || email.isBlank()) {
            return;
        }
        jdbcTemplate.update("DELETE FROM convidados_pendentes WHERE LOWER(email) = LOWER(?)", email.trim());
    }

    private String linkBase() {
        return (frontendBaseUrl != null && !frontendBaseUrl.isBlank())
                ? frontendBaseUrl.replaceAll("/$", "")
                : "http://localhost:4200";
    }

    private String linkCadastro(String token) {
        return linkBase() + "/cadastro?convite=" + token;
    }

    private String gerarToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
