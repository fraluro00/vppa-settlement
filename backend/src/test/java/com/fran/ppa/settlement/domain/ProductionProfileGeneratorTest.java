package com.fran.ppa.settlement.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ProductionProfileGeneratorTest {

    private static final BigDecimal CAPACITY = new BigDecimal("10.00");
    private static final long SEMILLA = 42L;
    private final ProductionProfileGenerator gen = new SyntheticProductionProfileGenerator();

    // Horas de noviembre (offset +01:00)
    private static OffsetDateTime horaNov(int h) {
        return OffsetDateTime.parse("2026-11-10T" + String.format("%02d", h) + ":00:00+01:00");
    }

    // Horas de julio (offset +02:00)
    private static OffsetDateTime horaJul(int h) {
        return OffsetDateTime.parse("2026-07-10T" + String.format("%02d", h) + ":00:00+02:00");
    }

    private static List<OffsetDateTime> horas24Nov() {
        return IntStream.range(0, 24).mapToObj(ProductionProfileGeneratorTest::horaNov).toList();
    }

    // ── Solar ─────────────────────────────────────────────────────────────────

    @Test
    void perfilSolarEsCeroPorLaNoche() {
        var perfil = gen.generate(EnergySource.SOLAR, CAPACITY, horas24Nov(), SEMILLA);
        // Noviembre: ventana 8–18 (exclusivo), horas 0–8 y 18–23 son 0
        for (int h : new int[]{0, 1, 2, 3, 4, 5, 6, 7, 8, 18, 19, 20, 21, 22, 23}) {
            assertThat(perfil.get(h).energyMwh())
                    .as("hora %d debería ser 0", h)
                    .isEqualByComparingTo(BigDecimal.ZERO);
        }
    }

    @Test
    void perfilSolarHoraEnVentanaEsPositivo() {
        var perfil = gen.generate(EnergySource.SOLAR, CAPACITY, horas24Nov(), SEMILLA);
        assertThat(perfil.get(13).energyMwh()).isGreaterThan(BigDecimal.ZERO);
    }

    @Test
    void perfilSolarAlcanzaElOchentaPorCientoEnElPico() {
        // Noviembre ventana 8–18: pico en hora 13 (sin(π·5/10) = 1)
        var perfil = gen.generate(EnergySource.SOLAR, CAPACITY, horas24Nov(), SEMILLA);
        assertThat(perfil.get(13).energyMwh()).isEqualByComparingTo("8.00");
    }

    @Test
    void perfilSolarVentanaJulioLas7SonPositivas() {
        // Julio ventana 6–21: hora 7 está dentro → positivo
        var hora7Jul = List.of(horaJul(7));
        var perfil = gen.generate(EnergySource.SOLAR, CAPACITY, hora7Jul, SEMILLA);
        assertThat(perfil.get(0).energyMwh()).isGreaterThan(BigDecimal.ZERO);
    }

    @Test
    void perfilSolarVentanaNoviembreLas7SonCero() {
        // Noviembre ventana 8–18: hora 7 ≤ start → cero
        var hora7Nov = List.of(horaNov(7));
        var perfil = gen.generate(EnergySource.SOLAR, CAPACITY, hora7Nov, SEMILLA);
        assertThat(perfil.get(0).energyMwh()).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void perfilSolarNuncaSuperaLaPotencia() {
        var perfil = gen.generate(EnergySource.SOLAR, CAPACITY, horas24Nov(), SEMILLA);
        perfil.forEach(hp ->
                assertThat(hp.energyMwh()).isLessThanOrEqualTo(CAPACITY));
    }

    // ── Eólico ────────────────────────────────────────────────────────────────

    @Test
    void perfilEolicoEsReproducibleConMismaSemilla() {
        var p1 = gen.generate(EnergySource.WIND, CAPACITY, horas24Nov(), SEMILLA);
        var p2 = gen.generate(EnergySource.WIND, CAPACITY, horas24Nov(), SEMILLA);
        for (int i = 0; i < p1.size(); i++) {
            assertThat(p1.get(i).energyMwh()).isEqualByComparingTo(p2.get(i).energyMwh());
        }
    }

    @Test
    void perfilEolicoCambiaSiCambiaSemilla() {
        var p1 = gen.generate(EnergySource.WIND, CAPACITY, horas24Nov(), 42L);
        var p2 = gen.generate(EnergySource.WIND, CAPACITY, horas24Nov(), 99L);
        boolean algunDiferente = false;
        for (int i = 0; i < p1.size(); i++) {
            if (p1.get(i).energyMwh().compareTo(p2.get(i).energyMwh()) != 0) {
                algunDiferente = true;
                break;
            }
        }
        assertThat(algunDiferente).isTrue();
    }

    @Test
    void perfilEolicoNuncaSuperaLaPotencia() {
        var perfil = gen.generate(EnergySource.WIND, CAPACITY, horas24Nov(), SEMILLA);
        perfil.forEach(hp ->
                assertThat(hp.energyMwh()).isLessThanOrEqualTo(CAPACITY));
    }

    @Test
    void perfilEolicoMediaEnRangoRazonable() {
        var perfil = gen.generate(EnergySource.WIND, CAPACITY, horas24Nov(), SEMILLA);
        BigDecimal suma = perfil.stream()
                .map(HourlyProduction::energyMwh)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal media = suma.divide(BigDecimal.valueOf(perfil.size()), 4,
                java.math.RoundingMode.HALF_EVEN);
        // Media esperada ≈ 0.30 * capacidad; rango amplio [0.15*C, 0.45*C]
        BigDecimal minMedia = CAPACITY.multiply(new BigDecimal("0.15"));
        BigDecimal maxMedia = CAPACITY.multiply(new BigDecimal("0.45"));
        assertThat(media).isGreaterThanOrEqualTo(minMedia);
        assertThat(media).isLessThanOrEqualTo(maxMedia);
    }

    @Test
    void perfilEolicoSaltosEntreHorasConsecutivasLimitados() {
        var perfil = gen.generate(EnergySource.WIND, CAPACITY, horas24Nov(), SEMILLA);
        BigDecimal maxSalto = CAPACITY.multiply(new BigDecimal("0.40"));
        for (int i = 1; i < perfil.size(); i++) {
            BigDecimal salto = perfil.get(i).energyMwh()
                    .subtract(perfil.get(i - 1).energyMwh())
                    .abs();
            assertThat(salto).isLessThanOrEqualTo(maxSalto);
        }
    }

    // ── DST ───────────────────────────────────────────────────────────────────

    @Test
    void generadorAceptaDiaDe25Horas() {
        // 2026-10-25: cambio de hora de otoño (25 horas)
        var horas25 = new ArrayList<OffsetDateTime>();
        // 00:00 y 01:00 en +02:00
        horas25.add(OffsetDateTime.parse("2026-10-25T00:00:00+02:00"));
        horas25.add(OffsetDateTime.parse("2026-10-25T01:00:00+02:00"));
        // 02:00 verano (+02:00) y 02:00 invierno (+01:00): dos instantes distintos
        horas25.add(OffsetDateTime.parse("2026-10-25T02:00:00+02:00"));
        horas25.add(OffsetDateTime.parse("2026-10-25T02:00:00+01:00"));
        // 03:00–23:00 en +01:00
        for (int h = 3; h <= 23; h++) {
            horas25.add(OffsetDateTime.parse(
                    "2026-10-25T" + String.format("%02d", h) + ":00:00+01:00"));
        }

        var perfil = gen.generate(EnergySource.SOLAR, CAPACITY, horas25, SEMILLA);

        assertThat(perfil).hasSize(25);
        // Las dos 02:00 locales son HourlyProduction con horas distintas
        assertThat(perfil.get(2).hour()).isNotEqualTo(perfil.get(3).hour());
    }

    // ── HourlyProduction validaciones ────────────────────────────────────────

    @Test
    void hourlyProductionRechazaEnergiaNegativa() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                new HourlyProduction(horaNov(10), new BigDecimal("-0.01")));
    }

    // ── EnergySource valueOf ──────────────────────────────────────────────────

    @Test
    void energySourceValueOfSolarYWindFuncionan() {
        assertThatCode(() -> {
            EnergySource.valueOf("SOLAR");
            EnergySource.valueOf("WIND");
        }).doesNotThrowAnyException();
    }

    // ── seedFor ───────────────────────────────────────────────────────────────

    @Test
    void seedForMismosParametrosProduceMismaSemilla() {
        var id = UUID.randomUUID();
        var day = LocalDate.of(2026, 11, 10);
        assertThat(ProductionProfileGenerator.seedFor(id, day))
                .isEqualTo(ProductionProfileGenerator.seedFor(id, day));
    }

    @Test
    void seedForDistintoContratoProduceSemillaDistinta() {
        var day = LocalDate.of(2026, 11, 10);
        var seed1 = ProductionProfileGenerator.seedFor(UUID.randomUUID(), day);
        var seed2 = ProductionProfileGenerator.seedFor(UUID.randomUUID(), day);
        assertThat(seed1).isNotEqualTo(seed2);
    }

    @Test
    void seedForDistintoDiaProduceSemillaDistinta() {
        var id = UUID.randomUUID();
        var seed1 = ProductionProfileGenerator.seedFor(id, LocalDate.of(2026, 11, 10));
        var seed2 = ProductionProfileGenerator.seedFor(id, LocalDate.of(2026, 11, 11));
        assertThat(seed1).isNotEqualTo(seed2);
    }
}
