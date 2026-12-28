package com.livraria.usuario.seguranca;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;

import org.junit.jupiter.api.Test;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

class JwtServiceTest {

    @Test
    void o_conteudo_do_token_fica_ilegivel() {
        String token = new JwtService(SEGREDO, UMA_HORA).gerarToken(EMAIL, 7L, "CLIENTE");

        String[] partes = token.split("\\.");
        String cabecalho = new String(Base64.getUrlDecoder().decode(partes[0]), StandardCharsets.UTF_8);
        String conteudo = new String(Base64.getUrlDecoder().decode(partes[3]), StandardCharsets.ISO_8859_1);

        assertThat(partes).hasSize(5);
        assertThat(cabecalho).contains("\"alg\":\"dir\"").contains("\"enc\":\"A256GCM\"");
        assertThat(conteudo).doesNotContain(EMAIL).doesNotContain("CLIENTE").doesNotContain("usuarioId");
    }

    @Test
    void token_apenas_assinado_nao_vale_mais() {
        String assinado = Jwts.builder()
                .subject(EMAIL)
                .claim("usuarioId", 7L)
                .claim("perfil", "ADMIN")
                .expiration(new Date(System.currentTimeMillis() + UMA_HORA))
                .signWith(Keys.hmacShaKeyFor(SEGREDO.getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertThat(new JwtService(SEGREDO, UMA_HORA).tokenValido(assinado)).isFalse();
    }

    @Test
    void token_alterado_nao_vale() {
        JwtService jwtService = new JwtService(SEGREDO, UMA_HORA);
        String token = jwtService.gerarToken(EMAIL, 7L, "CLIENTE");

        String[] partes = token.split("\\.");
        char primeiro = partes[3].charAt(0);
        partes[3] = (primeiro == 'A' ? 'B' : 'A') + partes[3].substring(1);

        assertThat(jwtService.tokenValido(String.join(".", partes))).isFalse();
    }

    private static final String EMAIL = "usuario@teste.com";
    private static final String SEGREDO = "segredo-de-teste-com-mais-de-32-caracteres-para-hs256";
    private static final String OUTRO_SEGREDO = "outro-segredo-de-teste-com-mais-de-32-caracteres!!";
    private static final long UMA_HORA = 3_600_000L;

    @Test
    void gera_token_valido_com_o_email_no_assunto() {
        JwtService jwtService = new JwtService(SEGREDO, UMA_HORA);

        String token = jwtService.gerarToken(EMAIL, 1L, "CLIENTE");

        assertThat(jwtService.tokenValido(token)).isTrue();
        assertThat(jwtService.extrairEmail(token)).isEqualTo(EMAIL);
    }

    @Test
    void o_token_carrega_o_id_do_usuario() {
        JwtService jwtService = new JwtService(SEGREDO, UMA_HORA);

        String token = jwtService.gerarToken(EMAIL, 7L, "CLIENTE");

        assertThat(jwtService.extrairUsuarioId(token)).isEqualTo(7L);
    }

    @Test
    void o_token_carrega_o_perfil_do_usuario() {
        JwtService jwtService = new JwtService(SEGREDO, UMA_HORA);

        String token = jwtService.gerarToken(EMAIL, 7L, "ADMIN");

        assertThat(jwtService.extrairPerfil(token)).isEqualTo("ADMIN");
    }

    @Test
    void token_expirado_nao_vale() {
        JwtService jaExpirado = new JwtService(SEGREDO, -1000L);

        String token = jaExpirado.gerarToken(EMAIL, 1L, "CLIENTE");

        assertThat(jaExpirado.tokenValido(token)).isFalse();
    }

    @Test
    void token_assinado_com_outro_segredo_nao_vale() {
        String token = new JwtService(SEGREDO, UMA_HORA).gerarToken(EMAIL, 1L, "CLIENTE");

        JwtService outraInstalacao = new JwtService(OUTRO_SEGREDO, UMA_HORA);

        assertThat(outraInstalacao.tokenValido(token)).isFalse();
    }

    @Test
    void texto_qualquer_nao_e_token() {
        JwtService jwtService = new JwtService(SEGREDO, UMA_HORA);

        assertThat(jwtService.tokenValido("nao-sou-um-token")).isFalse();
        assertThat(jwtService.tokenValido("")).isFalse();
    }
}