package com.saa.ejb.crd.service;

/**
 * Origen del dinero («canal») de un prestamo cuya operacion final es un PAGO SIN EVENTO (carga Petro/ARCH, migracion, o un pago que perdio su evento). Pura: sin base.
 * Se deduce solo de los rastros que hay en el propio pago y sus aportes (PGAP), nunca se supone. Reglas, en este orden:
 * <ol>
 * <li>tipo AJUSTE_D... (ajuste del cuadre): AJUSTE;</li>
 * <li>tipo MIGRACION, DEP o ANCLA: MIGRACION;</li>
 * <li>tipo DESCUENTO_NOMINA: DESCUENTO_ROL_PETRO;</li>
 * <li>el pago trae filial de la carga (CRAR.FLLLCDGO): ARCH si es la filial ARCH, DESCUENTO_ROL_PETRO si no;</li>
 * <li>NUEVO: el pago tiene aportes usados (PGAP) o su tipo es PAGO_APORTES: MIXTO si ademas hubo efectivo, APORTES_GARANTE si algun aporte es de otra entidad, APORTES si no;</li>
 * <li>si nada de lo anterior: SIN_DATO, con la causa dicha en texto (una PRECANCELACION suelta dice «precancelación sin evento»).</li>
 * </ol>
 */
public final class CanalPagoSinEvento {

    private static final double TOLERANCIA = 0.005;

    public static final String MIGRACION = "MIGRACION";
    public static final String DEP = "DEP";
    public static final String DESCUENTO_NOMINA = "DESCUENTO_NOMINA";
    public static final String PAGO_APORTES = "PAGO_APORTES";
    public static final String ANCLA = "ANCLA";
    public static final String PRECANCELACION = "PRECANCELACION";
    /** Prefijo de los pagos de ajuste del cuadre (AJUSTE_D294, AJUSTE_D303...). */
    public static final String PREFIJO_AJUSTE = "AJUSTE_D";

    /** El canal y, solo si es SIN_DATO, la causa. */
    public static final class Resultado {
        public final String canal;
        public final String causa;

        Resultado(String canal, String causa) {
            this.canal = canal;
            this.causa = causa;
        }
    }

    private CanalPagoSinEvento() {
    }

    public static Resultado clasificar(String tipoPago, Long idCarga, Long filialCarga, long filialArch, double aportes, double aportesGarante, double efectivo) {
        if (tipoPago != null && tipoPago.startsWith(PREFIJO_AJUSTE)) {
            return new Resultado(ReportePrestamoCanceladoService.CANAL_AJUSTE, null);
        }
        if (MIGRACION.equals(tipoPago) || DEP.equals(tipoPago) || ANCLA.equals(tipoPago)) {
            return new Resultado(ReportePrestamoCanceladoService.CANAL_MIGRACION, null);
        }
        if (DESCUENTO_NOMINA.equals(tipoPago)) {
            return new Resultado(ReportePrestamoCanceladoService.CANAL_DESCUENTO_ROL_PETRO, null);
        }
        if (filialCarga != null) {
            return new Resultado(filialCarga.longValue() == filialArch ? ReportePrestamoCanceladoService.CANAL_ARCH : ReportePrestamoCanceladoService.CANAL_DESCUENTO_ROL_PETRO, null);
        }
        if (aportes > TOLERANCIA || PAGO_APORTES.equals(tipoPago)) {
            if (efectivo > TOLERANCIA && aportes > TOLERANCIA) {
                return new Resultado(ReportePrestamoCanceladoService.CANAL_MIXTO, null);
            }
            if (aportesGarante > TOLERANCIA) {
                return new Resultado(ReportePrestamoCanceladoService.CANAL_APORTES_GARANTE, null);
            }
            return new Resultado(ReportePrestamoCanceladoService.CANAL_APORTES, null);
        }
        String causa;
        if (PRECANCELACION.equals(tipoPago) && idCarga == null) {
            causa = "precancelación sin evento: el evento se perdió y no hay carga ni aportes registrados";
        } else if (idCarga != null) {
            causa = "pago de una carga (código " + idCarga + ") cuya filial no está registrada: no se sabe si es Petro o ARCH";
        } else if (tipoPago == null) {
            causa = "pago sin evento, sin carga, sin tipo y sin aportes registrados";
        } else {
            causa = "pago sin evento ni carga (tipo " + tipoPago + ") y sin aportes registrados: no hay rastro del origen del dinero";
        }
        return new Resultado(ReportePrestamoCanceladoService.CANAL_SIN_DATO, causa);
    }
}
