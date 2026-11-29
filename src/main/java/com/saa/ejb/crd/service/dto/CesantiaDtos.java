package com.saa.ejb.crd.service.dto;

import java.util.ArrayList;
import java.util.List;

import com.saa.model.crd.Adjunto;
import com.saa.model.crd.Entidad;

/** Contrato de las acciones «Pasar a cesante» y «Reintegrar a activo» (campos públicos: Jackson los serializa tal cual). */
public final class CesantiaDtos {

    private CesantiaDtos() {
    }

    public static class PrestamoVigente {
        public Long idPrestamo;
        /** Número de operación (idAsoprep). */
        public Long idAsoprep;
        public String producto;
        public Long estado;
        public Double saldoCapital;
        public Double saldoTotal;
        public Double valorCuota;
        public Long cuotasEnMora;
    }

    public static class AporteQueDejaDeDescontarse {
        public Long idTipoAporte;
        public String nombre;
        public Double saldo;
    }

    /** GET /entd/{id}/previaCesante: solo lectura. */
    public static class PreviaCesante {
        public Long idEntidad;
        public Long estadoActual;
        /** Se puede pasar a cesante desde el estado actual. */
        public boolean puede;
        public String motivo;
        public List<PrestamoVigente> prestamosVigentes = new ArrayList<PrestamoVigente>();
        /** Si hay préstamos vigentes el POST exige {@code confirmar=true}. */
        public boolean requiereConfirmacion;
        /** Los tipos de aporte del partícipe: Petro deja de descontarlos al ser cesante. */
        public List<AporteQueDejaDeDescontarse> aportes = new ArrayList<AporteQueDejaDeDescontarse>();
        public String advertencia;
    }

    public static class ResultadoCesantia {
        public Entidad entidad;
        public Adjunto documento;
        public Long estadoAnterior;
        public Long estadoNuevo;
        public int prestamosVigentes;
    }
}
