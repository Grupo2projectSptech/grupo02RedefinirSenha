package com.outletparty.senha.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Regras do fluxo de redefinição (application.properties, prefixo "senha"). */
@ConfigurationProperties(prefix = "senha")
public record SenhaProperties(
        /** Quanto tempo o código vale. */
        Duration codigoValidade,
        /** Tentativas erradas antes de o código ser descartado. */
        int maxTentativas,
        /** Intervalo mínimo entre dois envios para o mesmo e-mail. */
        Duration intervaloReenvio,
        /** Máximo de pedidos de código por IP por hora. */
        int maxPedidosPorIpHora,
        /** Segredo do HMAC do código no Redis. Vazio = gera um aleatório ao subir (só dev). */
        String codigoSegredo,
        /** Remetente dos e-mails. */
        String remetente,
        /** Nome que aparece como remetente. */
        String remetenteNome,
        /** Link do front para a tela de login (botão do e-mail de confirmação). */
        String frontUrl
) {
}
