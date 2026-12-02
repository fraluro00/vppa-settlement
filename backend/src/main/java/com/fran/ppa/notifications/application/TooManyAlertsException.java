package com.fran.ppa.notifications.application;

import com.fran.ppa.shared.error.ConflictException;

/** El usuario ya tiene el máximo de alertas: 409, tiene que borrar alguna antes de crear otra. */
public class TooManyAlertsException extends ConflictException {

    public TooManyAlertsException(int max) {
        super("Has alcanzado el máximo de " + max + " alertas. Borra alguna para crear otra.");
    }
}
