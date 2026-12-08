package com.saa.ejb.crd.serviceImpl;

import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.crd.service.ReglaAnularSoloUltimo.PagoRef;
import com.saa.model.crd.PagoPrestamo;

/** saa.cobros.anularSoloUltimo: del PGPR a lo que la regla pura necesita. */
final class PagoRefs {
    private PagoRefs() {
    }

    static PagoRef de(PagoPrestamo p) {
        return new PagoRef(p.getCodigo(), p.getFecha(), p.getAnulado() != null && p.getAnulado().longValue() == 1L,
            p.getEventoPrestamo() != null ? p.getEventoPrestamo().getCodigo() : null,
            p.getCargaArchivo() != null ? p.getCargaArchivo().getCodigo() : null);
    }

    static List<PagoRef> de(List<PagoPrestamo> pagos) {
        List<PagoRef> r = new ArrayList<PagoRef>();
        if (pagos != null) {
            for (PagoPrestamo p : pagos) {
                r.add(de(p));
            }
        }
        return r;
    }
}
