package com.outletparty.senha.exception;

/** Código errado, expirado ou inexistente. A mensagem é sempre a mesma (não revela qual dos casos). */
public class CodigoInvalidoException extends RuntimeException {
    public CodigoInvalidoException() {
        super("Código inválido ou expirado. Solicite um novo código.");
    }
}
