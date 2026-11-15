package com.fran.ppa.contracts.domain;

/** Tipos de PPA que soporta la app. */
public enum PpaType {
    /** Precio fijo por cada MWh que produce la planta. */
    PAY_AS_PRODUCED,
    /** PPA financiero: solo se liquidan diferencias frente al precio de mercado. */
    VIRTUAL
}
