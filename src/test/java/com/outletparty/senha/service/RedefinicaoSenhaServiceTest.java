package com.outletparty.senha.service;

import com.outletparty.senha.config.SenhaProperties;
import com.outletparty.senha.exception.CodigoInvalidoException;
import com.outletparty.senha.exception.MuitasTentativasException;
import com.outletparty.senha.model.UsuarioConta;
import com.outletparty.senha.repository.UsuarioContaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RedefinicaoSenhaServiceTest {

    private final SenhaProperties props = new SenhaProperties(Duration.ofMinutes(15), 5, Duration.ofSeconds(60),
            10, "segredo-de-teste-com-32-bytes-ok!", "nao-responda@outletparty.com.br", "Outlet Party",
            "http://localhost:5173/login");

    private UsuarioContaRepository usuarios;
    private CodigoStore store;
    private EmailService email;
    private GeradorCodigo gerador;
    private PasswordEncoder encoder;
    private RedefinicaoSenhaService service;

    @BeforeEach
    void setUp() {
        usuarios = mock(UsuarioContaRepository.class);
        store = mock(CodigoStore.class);
        email = mock(EmailService.class);
        gerador = new GeradorCodigo(props);
        encoder = new BCryptPasswordEncoder(4); // custo baixo só para o teste ser rápido
        service = new RedefinicaoSenhaService(usuarios, store, gerador, email, encoder, props);
        when(store.contarPedidoDoIp(anyString())).thenReturn(1L);
        when(store.liberarEnvio(anyString(), any())).thenReturn(true);
    }

    private UsuarioConta conta() {
        return new UsuarioConta(7L, "Maria Silva", "maria@outlet.com", encoder.encode("antiga123"));
    }

    @Test
    void solicitarCodigo_emailExistente_salvaHashEEnviaEmail() {
        when(usuarios.findByEmailIgnoreCase("maria@outlet.com")).thenReturn(Optional.of(conta()));

        service.solicitarCodigo("  Maria@Outlet.com ", "1.2.3.4");

        verify(store).salvar(eq("maria@outlet.com"), anyString(), eq(Duration.ofMinutes(15)));
        verify(email).enviarCodigo(eq("maria@outlet.com"), eq("Maria Silva"), matches("\\d{6}"));
    }

    @Test
    void solicitarCodigo_emailInexistente_naoEnviaNadaENaoLancaErro() {
        when(usuarios.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());

        service.solicitarCodigo("ninguem@outlet.com", "1.2.3.4");

        verify(store, never()).salvar(anyString(), anyString(), any());
        verifyNoInteractions(email);
    }

    @Test
    void solicitarCodigo_dentroDoIntervalo_bloqueia() {
        when(store.liberarEnvio(anyString(), any())).thenReturn(false);
        assertThatThrownBy(() -> service.solicitarCodigo("maria@outlet.com", "1.2.3.4"))
                .isInstanceOf(MuitasTentativasException.class);
        verifyNoInteractions(email);
    }

    @Test
    void solicitarCodigo_ipComExcessoDePedidos_bloqueia() {
        when(store.contarPedidoDoIp("1.2.3.4")).thenReturn(11L);
        assertThatThrownBy(() -> service.solicitarCodigo("maria@outlet.com", "1.2.3.4"))
                .isInstanceOf(MuitasTentativasException.class);
    }

    @Test
    void redefinir_codigoCerto_trocaSenhaComBcryptERemoveCodigo() {
        UsuarioConta conta = conta();
        when(usuarios.findByEmailIgnoreCase("maria@outlet.com")).thenReturn(Optional.of(conta));
        when(store.buscar("maria@outlet.com")).thenReturn(Optional.of(
                new CodigoStore.CodigoSalvo(gerador.hash("maria@outlet.com", "123456"), 0)));

        service.redefinirSenha("maria@outlet.com", "123456", "novaSenha1", "1.2.3.4");

        assertThat(encoder.matches("novaSenha1", conta.getPassword())).isTrue();
        assertThat(conta.getPassword()).startsWith("$2a$");
        verify(usuarios).save(conta);
        verify(store).remover("maria@outlet.com");
        verify(email).enviarConfirmacao("maria@outlet.com", "Maria Silva");
    }

    @Test
    void redefinir_codigoErrado_contaTentativaENaoTrocaSenha() {
        when(store.buscar("maria@outlet.com")).thenReturn(Optional.of(
                new CodigoStore.CodigoSalvo(gerador.hash("maria@outlet.com", "123456"), 0)));
        when(store.registrarTentativaErrada("maria@outlet.com")).thenReturn(1L);

        assertThatThrownBy(() -> service.redefinirSenha("maria@outlet.com", "000000", "novaSenha1", "ip"))
                .isInstanceOf(CodigoInvalidoException.class);
        verify(usuarios, never()).save(any());
        verify(store, never()).remover(anyString());
    }

    @Test
    void redefinir_quintoErro_descartaCodigo() {
        when(store.buscar("maria@outlet.com")).thenReturn(Optional.of(
                new CodigoStore.CodigoSalvo(gerador.hash("maria@outlet.com", "123456"), 4)));
        when(store.registrarTentativaErrada("maria@outlet.com")).thenReturn(5L);

        assertThatThrownBy(() -> service.redefinirSenha("maria@outlet.com", "000000", "novaSenha1", "ip"))
                .isInstanceOf(MuitasTentativasException.class);
        verify(store).remover("maria@outlet.com");
    }

    @Test
    void redefinir_semCodigo_invalido() {
        when(store.buscar(anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.redefinirSenha("maria@outlet.com", "123456", "novaSenha1", "ip"))
                .isInstanceOf(CodigoInvalidoException.class);
    }

    @Test
    void codigoDeUmEmailNaoServeParaOutro() {
        String hashMaria = gerador.hash("maria@outlet.com", "123456");
        assertThat(gerador.confere("joao@outlet.com", "123456", hashMaria)).isFalse();
        assertThat(gerador.confere("maria@outlet.com", "123456", hashMaria)).isTrue();
    }

    @Test
    void novoCodigo_temSeisDigitos() {
        for (int i = 0; i < 200; i++) {
            assertThat(gerador.novoCodigo()).matches("\\d{6}");
        }
    }

    @Test
    void mascararEmail() {
        assertThat(EmailService.mascarar("fulano@gmail.com")).isEqualTo("fu***@gmail.com");
        assertThat(EmailService.primeiroNome("Maria Silva")).isEqualTo("Maria");
    }
}
