package com.fran.ppa.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * El texto no puede ocupar más de {@link #value()} bytes en UTF-8. {@code @Size} cuenta caracteres, y un
 * carácter puede ocupar de 1 a 4 bytes: para lo que se limita por bytes (la contraseña de bcrypt, que solo
 * usa los 72 primeros) no sirve. Un valor {@code null} es válido (para eso está {@code @NotNull}).
 */
@Documented
@Constraint(validatedBy = MaxUtf8BytesValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface MaxUtf8Bytes {

    int value();

    String message() default "no puede ocupar más de {value} bytes en UTF-8";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
