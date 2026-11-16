package com.fran.ppa.settlement.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Genera perfiles de producción sintéticos hora a hora.
 *
 * <p>Solar: curva seno ajustada a la ventana de luz del mes, pico al 80 % de la potencia.
 * Eólico: serie AR(1) suavizada con media ≈ 0.30 · capacidad, arrancando cerca de la media.
 *
 * <p>Las horas recibidas provienen de los precios del día, por lo que días de 23 o 25 horas
 * funcionan de forma transparente.
 */
public final class ProductionProfileGenerator {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final double SOLAR_PEAK_FACTOR = 0.80;
    private static final double WIND_MEAN = 0.30;
    private static final double WIND_AR_COEF = 0.80;
    private static final double WIND_NOISE_STD = 0.08;
    private static final double WIND_INIT_STD = 0.15;

    public List<HourlyProduction> generate(EnergySource source, BigDecimal capacityMw,
                                           List<OffsetDateTime> hours, long seed) {
        return switch (source) {
            case SOLAR -> generateSolar(capacityMw, hours);
            case WIND  -> generateWind(capacityMw, hours, seed);
        };
    }

    /**
     * Semilla determinista por contrato y día para el perfil eólico.
     * El mismo contractId y day siempre produce la misma semilla;
     * contratos o días distintos producen semillas distintas.
     */
    public static long seedFor(UUID contractId, LocalDate day) {
        return contractId.getMostSignificantBits()
               ^ contractId.getLeastSignificantBits()
               ^ day.toEpochDay();
    }

    private List<HourlyProduction> generateSolar(BigDecimal capacityMw, List<OffsetDateTime> hours) {
        var result = new ArrayList<HourlyProduction>(hours.size());
        for (var hour : hours) {
            var local = hour.atZoneSameInstant(MADRID);
            int h = local.getHour();
            int month = local.getMonthValue();
            int start = solarWindowStart(month);
            int end = solarWindowEnd(month);
            double factor = (h > start && h < end)
                    ? SOLAR_PEAK_FACTOR * Math.sin(Math.PI * (h - start) / (double) (end - start))
                    : 0.0;
            var energy = capacityMw.multiply(BigDecimal.valueOf(factor))
                    .setScale(2, RoundingMode.HALF_EVEN);
            result.add(new HourlyProduction(hour, energy));
        }
        return result;
    }

    private List<HourlyProduction> generateWind(BigDecimal capacityMw, List<OffsetDateTime> hours,
                                                long seed) {
        var rng = new Random(seed);
        var result = new ArrayList<HourlyProduction>(hours.size());
        double prev = clamp(WIND_MEAN + rng.nextGaussian() * WIND_INIT_STD);
        for (var hour : hours) {
            double factor = clamp(WIND_AR_COEF * prev
                    + (1 - WIND_AR_COEF) * WIND_MEAN
                    + rng.nextGaussian() * WIND_NOISE_STD);
            var energy = capacityMw.multiply(BigDecimal.valueOf(factor))
                    .setScale(2, RoundingMode.HALF_EVEN);
            result.add(new HourlyProduction(hour, energy));
            prev = factor;
        }
        return result;
    }

    private static int solarWindowStart(int month) {
        if (month == 3 || month == 4 || month == 9 || month == 10) return 7;
        if (month >= 5 && month <= 8) return 6;
        return 8; // nov–feb
    }

    private static int solarWindowEnd(int month) {
        if (month == 3 || month == 4 || month == 9 || month == 10) return 20;
        if (month >= 5 && month <= 8) return 21;
        return 18; // nov–feb
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
