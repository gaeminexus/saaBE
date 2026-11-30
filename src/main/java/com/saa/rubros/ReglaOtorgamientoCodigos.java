package com.saa.rubros;

/**
 * Códigos alternos de las reglas de otorgamiento (CRD.TPRQ.TPRQCDAL) y de los tipos de adjunto obligatorios (CRD.TPDJ.TPDJCDAL). El código busca cada regla por
 * estos valores, nunca por el nombre: el nombre y el valor los edita crédito. Ver docs/logica-negocio/crd/ANALISIS-REGLAS-OTORGAMIENTO.md y el script 438.
 */
public interface ReglaOtorgamientoCodigos {

    // ---- reglas que el código evalúa (las demás filas de la tabla se listan como «no evaluada»)
    String SOLICITUD_PENDIENTE = "SOLICITUD_PENDIENTE";
    String MINIMO_APORTACIONES = "MINIMO_APORTACIONES";
    String PORCENTAJE_ENDEUDAMIENTO = "PORCENTAJE_ENDEUDAMIENTO";
    String MINIMO_MESES_TRABAJO = "MINIMO_MESES_TRABAJO";
    String CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION = "CUOTAS_PAGADAS_QUIROGRAFARIO_NOVACION";
    String CUOTAS_PAGADAS_HIPOTECARIO_NOVACION = "CUOTAS_PAGADAS_HIPOTECARIO_NOVACION";
    String CUOTAS_PAGADAS_PRENDARIO_NOVACION = "CUOTAS_PAGADAS_PRENDARIO_NOVACION";
    String EDAD_MAXIMA = "EDAD_MAXIMA";
    String CUOTAS_VENCIDAS = "CUOTAS_VENCIDAS";
    String PLAZO_MAXIMO = "PLAZO_MAXIMO";
    String MONTO_CUOTA_JUBILADO = "MONTO_CUOTA_JUBILADO";
    /** Parámetro de la regla del endeudamiento: hasta este % de la remuneración fija la excepción del Comité puede salvar la capacidad; por encima, ni el Comité (no es una regla que se evalúe sola). */
    String EXCEPCION_CAPACIDAD = "EXCEPCION_CAPACIDAD";

    // ---- los requisitos de la reestructuración y sus tipos de adjunto equivalentes
    String SOLICITUD_FIRMADA = "SOLICITUD_FIRMADA";
    String DOCUMENTO_CAUSA = "DOCUMENTO_CAUSA";
    String INFORME_LEGAL_GARANTIA = "INFORME_LEGAL_GARANTIA";

    // ---- estados del resultado de una regla
    String CUMPLE = "CUMPLE";
    String NO_CUMPLE = "NO_CUMPLE";
    String NO_EVALUADA = "NO_EVALUADA";
}
