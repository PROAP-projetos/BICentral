package com.bicentral.bicentral_backend.service.admin;

import com.bicentral.bicentral_backend.dto.admin.UsuarioResponsavelDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminServiceResponsavelPendenteTest {

    private static final long ADMIN = 22L;
    private static final long NAO_ADMIN = 99L;
    private static final long USUARIO = 7L;
    private static final String NOME = "Maria da Silva";

    @Mock private JdbcTemplate jdbcTemplate;

    private AdminService service;

    @BeforeEach
    void setUp() {
        service = new AdminService(jdbcTemplate);
        when(jdbcTemplate.queryForObject(contains("admins_sistema"), eq(Integer.class), eq(ADMIN))).thenReturn(1);
        when(jdbcTemplate.queryForObject(contains("admins_sistema"), eq(Integer.class), eq(NAO_ADMIN))).thenReturn(0);
    }

    private void nomeNoPat(boolean existe) {
        when(jdbcTemplate.queryForObject(contains("pat_tarefas"), eq(Integer.class), eq(NOME))).thenReturn(existe ? 1 : 0);
    }

    @Test
    void nomeQueNaoExisteNoPatNaoViraPendente() {
        nomeNoPat(false);
        assertFalse(service.registrarPendente(USUARIO, NOME));
        verify(jdbcTemplate, never()).update(contains("INSERT INTO usuario_responsavel_pendente"), any(), any());
    }

    @Test
    void nomeDoPatViraPendenteENaoVinculoDireto() {
        nomeNoPat(true);
        assertTrue(service.registrarPendente(USUARIO, "  " + NOME + "  "));
        verify(jdbcTemplate).update(contains("INSERT INTO usuario_responsavel_pendente"), eq(USUARIO), eq(NOME));
        verify(jdbcTemplate, never()).queryForObject(contains("INSERT INTO usuario_responsavel "), eq(Long.class), any(), any());
    }

    @Test
    void nomeEmBrancoEhIgnorado() {
        assertFalse(service.registrarPendente(USUARIO, "   "));
        verify(jdbcTemplate, never()).update(contains("usuario_responsavel_pendente"), any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void aprovarCriaVinculoEApagaPendente() {
        when(jdbcTemplate.queryForList(contains("FROM usuario_responsavel_pendente"), eq(String.class), eq(USUARIO)))
                .thenReturn(List.of(NOME));
        when(jdbcTemplate.queryForObject(contains("INSERT INTO usuario_responsavel "), eq(Long.class), eq(USUARIO), eq(NOME)))
                .thenReturn(5L);
        when(jdbcTemplate.queryForObject(contains("WHERE ur.id = ?"), any(RowMapper.class), eq(5L)))
                .thenReturn(new UsuarioResponsavelDTO(5L, USUARIO, "maria", "maria@uft.edu.br", NOME, null));

        service.aprovarPendente(ADMIN, USUARIO);

        verify(jdbcTemplate).queryForObject(contains("INSERT INTO usuario_responsavel "), eq(Long.class), eq(USUARIO), eq(NOME));
        verify(jdbcTemplate).update(contains("DELETE FROM usuario_responsavel_pendente"), eq(USUARIO));
    }

    @Test
    void aprovarSemPedidoDa404() {
        when(jdbcTemplate.queryForList(contains("FROM usuario_responsavel_pendente"), eq(String.class), eq(USUARIO)))
                .thenReturn(List.of());
        assertThrows(ResponseStatusException.class, () -> service.aprovarPendente(ADMIN, USUARIO));
    }

    @Test
    void recusarSoApagaOPendente() {
        when(jdbcTemplate.update(contains("DELETE FROM usuario_responsavel_pendente"), eq(USUARIO))).thenReturn(1);
        service.recusarPendente(ADMIN, USUARIO);
        verify(jdbcTemplate, never()).queryForObject(contains("INSERT INTO usuario_responsavel "), eq(Long.class), anyLong(), anyString());
    }

    @Test
    void naoAdminNaoAprovaNemRecusaNemLista() {
        assertThrows(ResponseStatusException.class, () -> service.aprovarPendente(NAO_ADMIN, USUARIO));
        assertThrows(ResponseStatusException.class, () -> service.recusarPendente(NAO_ADMIN, USUARIO));
        assertThrows(ResponseStatusException.class, () -> service.listarPendentes(NAO_ADMIN));
    }
}
