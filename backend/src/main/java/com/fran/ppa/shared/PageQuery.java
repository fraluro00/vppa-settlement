package com.fran.ppa.shared;

import com.fran.ppa.shared.error.InvalidRequestException;

public record PageQuery(int page, int size) {

    public static final int MAX_SIZE = 100;
    public static final int DEFAULT_SIZE = 20;

    public PageQuery {
        if (page < 0 || size < 1) {
            throw new InvalidRequestException("Parámetros de paginación inválidos");
        }
        if (size > MAX_SIZE) {
            throw new InvalidRequestException("El tamaño de página no puede superar " + MAX_SIZE);
        }
    }
}
