package com.outletparty.senha.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * Guarda os códigos no Redis (o mesmo Redis do backend, com prefixo próprio).
 *
 *   outletparty::senha::codigo::<email>    hash {hash, tentativas}  TTL = validade do código
 *   outletparty::senha::reenvio::<email>   "1"                      TTL = intervalo de reenvio
 *   outletparty::senha::ip::<ip>           contador                 TTL = 1 hora
 *
 * O código em si NUNCA é gravado, só o HMAC dele. Como tudo tem TTL, não precisa de job de limpeza.
 */
@Component
public class CodigoStore {

    static final String PREFIXO = "outletparty::senha::";

    private final StringRedisTemplate redis;

    public CodigoStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public record CodigoSalvo(String hash, int tentativas) {
    }

    public void salvar(String email, String hash, Duration validade) {
        String chave = chaveCodigo(email);
        redis.delete(chave); // um código novo invalida o anterior
        redis.opsForHash().putAll(chave, Map.of("hash", hash, "tentativas", "0"));
        redis.expire(chave, validade);
    }

    public Optional<CodigoSalvo> buscar(String email) {
        Map<Object, Object> dados = redis.opsForHash().entries(chaveCodigo(email));
        if (dados == null || dados.get("hash") == null) {
            return Optional.empty();
        }
        int tentativas = Integer.parseInt(String.valueOf(dados.getOrDefault("tentativas", "0")));
        return Optional.of(new CodigoSalvo(String.valueOf(dados.get("hash")), tentativas));
    }

    /** Soma 1 às tentativas erradas e devolve o total. */
    public long registrarTentativaErrada(String email) {
        Long total = redis.opsForHash().increment(chaveCodigo(email), "tentativas", 1);
        return total == null ? Long.MAX_VALUE : total;
    }

    public void remover(String email) {
        redis.delete(chaveCodigo(email));
    }

    /** true = pode enviar agora (e já marca o intervalo); false = ainda dentro do intervalo de reenvio. */
    public boolean liberarEnvio(String email, Duration intervalo) {
        Boolean ok = redis.opsForValue().setIfAbsent(PREFIXO + "reenvio::" + email, "1", intervalo);
        return Boolean.TRUE.equals(ok);
    }

    /** Conta mais um pedido vindo deste IP na última hora e devolve o total. */
    public long contarPedidoDoIp(String ip) {
        String chave = PREFIXO + "ip::" + ip;
        Long total = redis.opsForValue().increment(chave);
        if (total != null && total == 1L) {
            redis.expire(chave, Duration.ofHours(1));
        }
        return total == null ? 0 : total;
    }

    private static String chaveCodigo(String email) {
        return PREFIXO + "codigo::" + email;
    }
}
