package com.saa.ejb.crd.service;

/**
 * K02 (P3-e1): el avaluo del bien de un prestamo HIPOTECARIO ({@code CRD.PRST.PRSTVLGR}, {@code Prestamo.valorGarantia}). La baja de la garantia (C31) usa el valor de entrada y, si no hay, la
 * suma asegurada; el avaluo no lo escribia nadie. Con {@code saa.prestamo.avaluoHipotecarioObligatorio} (APAGADA por defecto): (1) aprobar un hipotecario exige {@code valorGarantia > 0};
 * (2) guardar el prestamo conserva el avaluo ya guardado si el cuerpo no lo trae (un PUT parcial no lo borra). Apagada, ninguna de las dos cosas: como hoy.
 */
public final class ReglaAvaluoHipotecario {

    public static final String PROPIEDAD = "saa.prestamo.avaluoHipotecarioObligatorio";

    private ReglaAvaluoHipotecario() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    public static boolean esHipotecario(String tipoPrestamoNombre) {
        return tipoPrestamoNombre != null && "HIPOTECARIO".equals(tipoPrestamoNombre.trim().toUpperCase());
    }

    /** Texto de error si falta el avaluo de un hipotecario, o {@code null} si esta bien (o no aplica). */
    public static String errorAlAprobar(String tipoPrestamoNombre, Double valorGarantia, boolean propiedadEncendida) {
        if (!propiedadEncendida || !esHipotecario(tipoPrestamoNombre)) {
            return null;
        }
        if (valorGarantia == null || valorGarantia <= 0.0) {
            return "AVALUO_REQUERIDO: falta el avalúo del bien hipotecado (valorGarantia): sin él no se aprueba el préstamo hipotecario.";
        }
        return null;
    }

    /** El avaluo que se guarda: el del cuerpo si trae; si no, el ya guardado (solo con la propiedad encendida). */
    public static Double aGuardar(Double delCuerpo, Double yaGuardado, boolean propiedadEncendida) {
        if (propiedadEncendida && delCuerpo == null) {
            return yaGuardado;
        }
        return delCuerpo;
    }
}
