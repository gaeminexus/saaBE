package com.saa.ejb.crd.util;

import java.util.ArrayList;
import java.util.List;

import com.saa.basico.util.IncomeException;

/**
 * L-4: la ficha del partícipe no trae los datos obligatorios o su identificación no es válida / ya está registrada.
 * Mensaje: {@code DATOS_OBLIGATORIOS_PARTICIPE: COD (Etiqueta); COD (Etiqueta)}, con TODOS los campos que fallan. Los REST la
 * atrapan antes del catch genérico y responden 400 con ese texto. Nunca lleva la cédula ni el nombre de nadie.
 */
public class DatosObligatoriosParticipeException extends IncomeException {

    private static final long serialVersionUID = 1L;

    public static final String PREFIJO = "DATOS_OBLIGATORIOS_PARTICIPE: ";

    private final List<String> codigos;

    /** @param codigos códigos de error de {@link ObligatoriosFichaParticipe}; el mensaje arma {@code COD (Etiqueta)} de cada uno. */
    public DatosObligatoriosParticipeException(List<String> codigos) {
        super(armar(codigos, null));
        this.codigos = new ArrayList<>(codigos);
    }

    /**
     * Para IDENTIFICACION_YA_REGISTRADA: el texto dice solo el código de la otra entidad (no la cédula ni el nombre).
     *
     * @param codigos         los códigos, incluido IDENTIFICACION_YA_REGISTRADA
     * @param codigoOtraEntidad código de la entidad que ya tiene esa identificación (puede ser null, p. ej. en EXTR)
     */
    public DatosObligatoriosParticipeException(List<String> codigos, Long codigoOtraEntidad) {
        super(armar(codigos, codigoOtraEntidad));
        this.codigos = new ArrayList<>(codigos);
    }

    public List<String> getCodigos() {
        return codigos;
    }

    private static String armar(List<String> codigos, Long codigoOtraEntidad) {
        StringBuilder sb = new StringBuilder(PREFIJO);
        for (int i = 0; i < codigos.size(); i++) {
            if (i > 0) {
                sb.append("; ");
            }
            String c = codigos.get(i);
            if (ObligatoriosFichaParticipe.IDENTIFICACION_YA_REGISTRADA.equals(c) && codigoOtraEntidad != null) {
                sb.append(c).append(" (Identificación ya registrada en la entidad ").append(codigoOtraEntidad).append(")");
            } else {
                sb.append(ObligatoriosFichaParticipe.item(c));
            }
        }
        return sb.toString();
    }
}
