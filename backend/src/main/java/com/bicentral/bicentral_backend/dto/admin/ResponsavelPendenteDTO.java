package com.bicentral.bicentral_backend.dto.admin;

import java.time.OffsetDateTime;

/**
 * Nome do PAT escolhido pela pessoa no cadastro, aguardando aprovação de um admin.
 * {@code vinculadoA} traz o username de outra conta que já tem esse nome, ou null.
 */
public record ResponsavelPendenteDTO(
        Long usuarioId,
        String usuarioNome,
        String usuarioEmail,
        String nomeResponsavel,
        String vinculadoA,
        OffsetDateTime criadoEm
) {}
