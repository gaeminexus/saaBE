package com.saa.ejb.cxc.util;

import com.saa.basico.util.IncomeException;

/** Un comprobante electrónico con número asignado no se borra: el número ya se usó, y puede estar en el SRI. */
public final class ComprobanteConNumero {

    private ComprobanteConNumero() {
    }

    public static void exigirSinNumero(Long id, String numero, String documento) throws IncomeException {
        if (numero != null && !numero.trim().isEmpty()) {
            throw new IncomeException("COMPROBANTE_CON_NUMERO: no se puede eliminar " + documento + " N° " + numero
                    + " (id " + id + "): ya tiene número asignado. Si no debe quedar vigente, anúlela.");
        }
    }
}
