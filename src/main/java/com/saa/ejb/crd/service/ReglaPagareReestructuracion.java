package com.saa.ejb.crd.service;

import com.saa.rubros.PlantillasCredito;

/**
 * K03 (P3-e1): en una REESTRUCTURACION el pagare del original sale de las cuentas de orden y entra el del nuevo por su monto (como ya hace la novacion quirografaria, plantillas 2 y 3 con las
 * lineas 11-14). Hoy la reestructuracion no mueve el pagare: las cuentas de orden quedan con el del original. Con {@code saa.reestructuracion.pagare} (APAGADA por defecto) las plantillas de
 * reestructuracion (4, 5, 6, 7, 10, 11, 14, 15) llevan CUATRO lineas nuevas: aux1 16 (orden, HABER, sale el original), 17 (garantia, DEBE, sale el original), 18 (orden, DEBE, entra el nuevo) y
 * 19 (garantia, HABER, entra el nuevo). Las cuentas van por plantilla (semilla crd/sql/419 para 4-7; 10, 11, 14 y 15 las define contabilidad). Sin la linea, falla ruidoso.
 */
public final class ReglaPagareReestructuracion {

    public static final String PROPIEDAD = "saa.reestructuracion.pagare";

    /** Lineas aux1 de la plantilla de reestructuracion (16-19: las 1-15 ya estan en uso en esas plantillas). */
    public static final int ORDEN_SALE_ORIGINAL = 16;
    public static final int GARANTIA_SALE_ORIGINAL = 17;
    public static final int ORDEN_ENTRA_NUEVO = 18;
    public static final int GARANTIA_ENTRA_NUEVO = 19;

    private ReglaPagareReestructuracion() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** ¿La plantilla (alterno) es de REESTRUCTURACION? (no la novacion 2 y 3, que ya llevan su pagare). */
    public static boolean esReestructuracion(int alterno) {
        return alterno == PlantillasCredito.REESTRUCTURACION_QUIROGRAFARIO || alterno == PlantillasCredito.REESTRUCTURACION_QUIROGRAFARIO_RENOVADO
                || alterno == PlantillasCredito.REESTRUCTURACION_QUIROGRAFARIO_ATRASO || alterno == PlantillasCredito.REESTRUCTURACION_QUIROGRAFARIO_RENOVADO_ATRASO
                || alterno == PlantillasCredito.REESTRUCTURACION_PRENDARIO || alterno == PlantillasCredito.REESTRUCTURACION_PRENDARIO_ATRASO
                || alterno == PlantillasCredito.REESTRUCTURACION_HIPOTECARIO || alterno == PlantillasCredito.REESTRUCTURACION_HIPOTECARIO_ATRASO;
    }

    /** Si se emiten las lineas de pagare: propiedad encendida y plantilla de reestructuracion. */
    public static boolean aplica(boolean propiedadEncendida, int alterno) {
        return propiedadEncendida && esReestructuracion(alterno);
    }

    /** Error si el monto del pagare original no sirve para dar de baja su garantia, o {@code null}. */
    public static String errorDeMontoOriginal(double montoOriginal, double tolerancia) {
        if (Math.round(montoOriginal * 100.0) / 100.0 <= tolerancia) {
            return "El préstamo original de la reestructuración no tiene monto entregado: no se puede dar de baja su pagaré en cuentas de orden.";
        }
        return null;
    }
}
