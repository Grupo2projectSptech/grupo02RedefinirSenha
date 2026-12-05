package com.outletparty.senha.service;

import com.outletparty.senha.config.SenhaProperties;
import com.outletparty.senha.exception.CodigoInvalidoException;
import com.outletparty.senha.exception.MuitasTentativasException;
import com.outletparty.senha.model.UsuarioConta;
import com.outletparty.senha.repository.UsuarioContaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Service
public class RedefinicaoSenhaService {

    /** Mesmo nome de logger de segurança do backend (OWASP A09). */
    private static final Logger secLog = LoggerFactory.getLogger("SEGURANCA");

    private final UsuarioContaRepository usuarios;
    private final CodigoStore store;
    private final GeradorCodigo gerador;
    private final EmailService email;
    private final PasswordEncoder passwordEncoder;
    private final SenhaProperties props;

    public RedefinicaoSenhaService(UsuarioContaRepository usuarios, CodigoStore store, GeradorCodigo gerador,
                                   EmailService email, PasswordEncoder passwordEncoder, SenhaProperties props) {
        this.usuarios = usuarios;
        this.store = store;
        this.gerador = gerador;
        this.email = email;
        this.passwordEncoder = passwordEncoder;
        this.props = props;
    }

    /**
     * Passo 1. A resposta para o cliente é SEMPRE a mesma, exista o e-mail ou não
     * (não dá para descobrir quem tem conta). Os limites valem para qualquer e-mail.
     */
    public void solicitarCodigo(String emailInformado, String ip) {
        String emailNorm = normalizar(emailInformado);

        if (store.contarPedidoDoIp(ip) > props.maxPedidosPorIpHora()) {
            secLog.warn("senha_codigo_bloqueado_ip ip={}", ip);
            throw new MuitasTentativasException("Muitas solicitações. Tente novamente mais tarde.");
        }
        if (!store.liberarEnvio(emailNorm, props.intervaloReenvio())) {
            throw new MuitasTentativasException("Aguarde " + props.intervaloReenvio().toSeconds()
                    + " segundos para pedir um novo código.");
        }

        Optional<UsuarioConta> conta = usuarios.findByEmailIgnoreCase(emailNorm);
        if (conta.isEmpty()) {
            secLog.info("senha_codigo_email_inexistente ip={}", ip);
            return;
        }

        String codigo = gerador.novoCodigo();
        store.salvar(emailNorm, gerador.hash(emailNorm, codigo), props.codigoValidade());
        email.enviarCodigo(conta.get().getEmail(), conta.get().getNome(), codigo);
        secLog.info("senha_codigo_enviado ip={} usuarioId={}", ip, conta.get().getId());
    }

    /** Passo 2 (opcional no front): só confere, não gasta o código. */
    public void validarCodigo(String emailInformado, String codigo) {
        conferir(normalizar(emailInformado), codigo);
    }

    /** Passo 3: confere o código, grava a nova senha com BCrypt e invalida o código. */
    @Transactional
    public void redefinirSenha(String emailInformado, String codigo, String novaSenha, String ip) {
        String emailNorm = normalizar(emailInformado);
        conferir(emailNorm, codigo);

        UsuarioConta conta = usuarios.findByEmailIgnoreCase(emailNorm)
                .orElseThrow(CodigoInvalidoException::new);

        conta.trocarSenha(passwordEncoder.encode(novaSenha));
        usuarios.save(conta);
        store.remover(emailNorm); // código é de uso único

        secLog.info("senha_redefinida ip={} usuarioId={}", ip, conta.getId());
        email.enviarConfirmacao(conta.getEmail(), conta.getNome());
    }

    private void conferir(String emailNorm, String codigo) {
        CodigoStore.CodigoSalvo salvo = store.buscar(emailNorm).orElseThrow(CodigoInvalidoException::new);

        if (salvo.tentativas() >= props.maxTentativas()) {
            store.remover(emailNorm);
            throw new MuitasTentativasException("Muitas tentativas erradas. Solicite um novo código.");
        }
        if (!gerador.confere(emailNorm, codigo, salvo.hash())) {
            long erros = store.registrarTentativaErrada(emailNorm);
            if (erros >= props.maxTentativas()) {
                store.remover(emailNorm);
                secLog.warn("senha_codigo_descartado_tentativas email={}", EmailService.mascarar(emailNorm));
                throw new MuitasTentativasException("Muitas tentativas erradas. Solicite um novo código.");
            }
            throw new CodigoInvalidoException();
        }
    }

    static String normalizar(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
