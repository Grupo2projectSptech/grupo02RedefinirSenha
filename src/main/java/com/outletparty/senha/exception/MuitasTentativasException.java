package com.outletparty.senha.exception;

public class MuitasTentativasException extends RuntimeException {
    public MuitasTentativasException(String mensagem) {
        super(mensagem);
    }
}
