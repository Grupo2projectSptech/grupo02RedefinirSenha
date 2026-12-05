package com.outletparty.senha;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Microsserviço de redefinição de senha do Outlet Party.
 *
 * Fluxo:
 *  1. POST /api/senha/esqueci        → gera um código de 6 dígitos e envia por e-mail
 *  2. POST /api/senha/validar-codigo → (opcional) confere o código antes de mostrar o campo de senha
 *  3. POST /api/senha/redefinir      → troca a senha (BCrypt, igual ao backend) e envia e-mail de confirmação
 *
 * Roda separado do backend principal (porta 8081). Os dois usam o mesmo MySQL
 * (tabela "usuarios") e o mesmo Redis; o Nginx encaminha /api/senha/ para cá.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableAsync
public class SenhaServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(SenhaServiceApplication.class, args);
    }
}
