package com.outletparty.senha.service;

import com.outletparty.senha.config.SenhaProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Gera o código de 6 dígitos (SecureRandom) e calcula o HMAC-SHA256 que vai para o Redis.
 * Com HMAC + segredo, quem lê o Redis não consegue descobrir o código por força bruta.
 */
@Component
public class GeradorCodigo {

    private static final Logger log = LoggerFactory.getLogger(GeradorCodigo.class);

    private final SecureRandom random = new SecureRandom();
    private final byte[] segredo;

    public GeradorCodigo(SenhaProperties props) {
        String s = props.codigoSegredo();
        if (s == null || s.isBlank()) {
            byte[] aleatorio = new byte[32];
            random.nextBytes(aleatorio);
            this.segredo = aleatorio;
            log.warn("SENHA_CODIGO_SEGREDO não definido: usando segredo aleatório em memória (códigos se perdem ao reiniciar). Defina em produção.");
        } else {
            this.segredo = s.getBytes(StandardCharsets.UTF_8);
        }
    }

    public String novoCodigo() {
        return String.format("%06d", random.nextInt(1_000_000));
    }

    public String hash(String email, String codigo) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(segredo, "HmacSHA256"));
            byte[] h = mac.doFinal((email + ":" + codigo).getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(h);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC indisponível", e);
        }
    }

    /** Comparação em tempo constante (não vaza, pelo tempo de resposta, quantos caracteres batem). */
    public boolean confere(String email, String codigo, String hashSalvo) {
        return MessageDigest.isEqual(
                hash(email, codigo).getBytes(StandardCharsets.UTF_8),
                hashSalvo.getBytes(StandardCharsets.UTF_8));
    }
}
