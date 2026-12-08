package com.saa.ejb.crd.service;

import java.util.ArrayList;
import java.util.List;

import com.saa.rubros.EstadoDesembolso;
import com.saa.rubros.EstadoPagoProgramado;
import com.saa.rubros.EstadoPrestamo;

/**
 * Reglas puras de la orden de desembolso por acta (crd/DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md): cuándo un préstamo está «por desembolsar» (§4), cómo
 * se numera el desembolso, qué nivel toca autorizar y quién puede, y cuándo se puede editar, devolver, anular o retirar. Sin base, sin red, sin
 * EJB: la suite {@code DesembolsoPruebas} la cubre. Los códigos de error van como prefijo («CODIGO: texto») para que la capa REST los traduzca.
 * Sin propiedad: el sistema siempre trabaja así.
 */
public final class ReglaDesembolso {

    /** Tolerancia de dinero (un centavo). */
    public static final double TOLERANCIA = 0.005;

    /** Operación de un préstamo que no mueve dinero: no entra a un desembolso. */
    public static final String REESTRUCTURACION = "REESTRUCTURACION";

    public static final String PRESTAMO_NO_APROBADO = "PRESTAMO_NO_APROBADO";
    public static final String REESTRUCTURACION_NO_DESEMBOLSA = "REESTRUCTURACION_NO_DESEMBOLSA";
    public static final String NETO_NO_POSITIVO = "NETO_NO_POSITIVO";
    public static final String ORDEN_VIVA = "ORDEN_VIVA";
    public static final String SIN_PAGARE = "SIN_PAGARE";
    public static final String YA_EN_DESEMBOLSO = "YA_EN_DESEMBOLSO";
    /** Novación cuyo cálculo (prepararDesembolso) no pudo hacerse: el motivo viene de sustitución, tal cual. */
    public static final String NOVACION_NO_NOVABLE = "NOVACION_NO_NOVABLE";

    private static final String NOVACION_OPERACION = EstadoDesembolso.OPERACION_NOVACION;

    private ReglaDesembolso() {
    }

    /** Lo que se sabe de un préstamo para decidir si está por desembolsar. */
    public static final class Entrada {
        public Long idEstado;
        /** NUEVO, NOVACION o REESTRUCTURACION (ver {@link #operacionDe}). */
        public String operacion;
        /** Neto a desembolsar: monto, o neto de la novación. */
        public double neto;
        /** PRSTIDPG; nulo si no tiene orden. */
        public Long idOrden;
        /** Estado de la orden en Tesorería (EstadoPagoProgramado); nulo si no hay orden o no se encontró. */
        public Integer estadoOrden;
        /** PRSTFCFP no nulo. */
        public boolean pagareFirmado;
        /** Fila vigente en un desembolso que no está anulado. */
        public boolean enDesembolsoVigente;
        /** Novación que sustitución no pudo calcular (motivoNoNovable); nulo si se calculó. */
        public String motivoNoNovable;
    }

    /** Resultado: las condiciones del §4 que fallan; vacío = por desembolsar. */
    public static final class Resultado {
        public final List<String> motivos = new ArrayList<String>();
        /** Texto del motivo de sustitución cuando {@link #NOVACION_NO_NOVABLE}; nulo en los demás casos. */
        public String detalleNoNovable;

        public boolean porDesembolsar() {
            return motivos.isEmpty();
        }

        /** Aprobado y todo en orden salvo el pagaré: es la pestaña «Sin pagaré» de solo lectura. */
        public boolean faltaSoloPagare() {
            return motivos.size() == 1 && SIN_PAGARE.equals(motivos.get(0));
        }

        /**
         * Aprobado, que genera orden (no reestructuración), sin orden viva y fuera de un desembolso vigente, pero que falla por algo distinto de
         * «falta pagaré»: no está en «por desembolsar» ni en «sin pagaré» y no puede quedar invisible. (Si además le falta el pagaré, igual entra.)
         */
        public boolean observado() {
            if (motivos.isEmpty() || motivos.contains(PRESTAMO_NO_APROBADO) || motivos.contains(REESTRUCTURACION_NO_DESEMBOLSA)
                || motivos.contains(ORDEN_VIVA) || motivos.contains(YA_EN_DESEMBOLSO)) {
                return false;
            }
            return !faltaSoloPagare();
        }
    }

    /** NUEVO si no sustituye a otro; si sustituye, NOVACION o REESTRUCTURACION según el producto. */
    public static String operacionDe(Long idPrestamoOriginal, boolean novacion) {
        if (idPrestamoOriginal == null) {
            return EstadoDesembolso.OPERACION_NUEVO;
        }
        return novacion ? EstadoDesembolso.OPERACION_NOVACION : REESTRUCTURACION;
    }

    /** Texto para el usuario de cada motivo de la regla; el de la novación no novable es el de sustitución, sin tocar. */
    public static String textoDeMotivo(String motivo, String detalleNoNovable) {
        if (NOVACION_NO_NOVABLE.equals(motivo)) {
            return "Novación que no se puede calcular: " + (detalleNoNovable != null ? detalleNoNovable : "sin detalle de sustitución") ;
        }
        if (NETO_NO_POSITIVO.equals(motivo)) {
            return "El neto a desembolsar no es positivo.";
        }
        if (SIN_PAGARE.equals(motivo)) {
            return "Falta el pagaré firmado.";
        }
        return motivo;
    }

    /** Las cinco condiciones del §4. */
    public static Resultado evaluar(Entrada e) {
        Resultado r = new Resultado();
        if (e == null || e.idEstado == null || e.idEstado.longValue() != EstadoPrestamo.APROBADO) {
            r.motivos.add(PRESTAMO_NO_APROBADO);
            return r;
        }
        if (REESTRUCTURACION.equals(e.operacion)) {
            r.motivos.add(REESTRUCTURACION_NO_DESEMBOLSA);
        } else if (NOVACION_OPERACION.equals(e.operacion) && e.motivoNoNovable != null) {
            r.motivos.add(NOVACION_NO_NOVABLE);
            r.detalleNoNovable = e.motivoNoNovable;
        } else if (e.neto <= TOLERANCIA) {
            r.motivos.add(NETO_NO_POSITIVO);
        }
        if (e.idOrden != null && !ordenMuerta(e.estadoOrden)) {
            r.motivos.add(ORDEN_VIVA);
        }
        if (e.enDesembolsoVigente) {
            r.motivos.add(YA_EN_DESEMBOLSO);
        }
        if (!e.pagareFirmado) {
            r.motivos.add(SIN_PAGARE);
        }
        return r;
    }

    /** Una orden ANULADA (5) o RECHAZADA (4) ya no cuenta como viva. Estado nulo (la orden no se encontró) tampoco: no hay orden que esperar. */
    public static boolean ordenMuerta(Integer estadoOrden) {
        return estadoOrden == null || estadoOrden.intValue() == EstadoPagoProgramado.ANULADO
            || estadoOrden.intValue() == EstadoPagoProgramado.RECHAZADO;
    }

    /** Estado para leer en pantalla o en el acta: «En preparación», «En autorización», «Autorizado», «Anulado». */
    public static String estadoLegible(int estado) {
        switch (estado) {
        case EstadoDesembolso.EN_PREPARACION: return "En preparación";
        case EstadoDesembolso.EN_AUTORIZACION: return "En autorización";
        case EstadoDesembolso.AUTORIZADO: return "Autorizado";
        case EstadoDesembolso.ANULADO: return "Anulado";
        default: return "Estado " + estado;
        }
    }

    /** DES-001-2026: correlativo de tres cifras como mínimo y el año. */
    public static String numero(long correlativo, long anio) {
        return String.format("DES-%03d-%d", correlativo, anio);
    }

    // ------------------------------------------------------------------ niveles

    /** Primer orden activo que todavía no tiene autorización vigente; nulo si ya pasaron todos. Los niveles se autorizan en orden. */
    public static Long nivelPendiente(List<Long> ordenesActivos, List<Long> ordenesAutorizados) {
        if (ordenesActivos == null) {
            return null;
        }
        Long menor = null;
        for (Long orden : ordenesActivos) {
            if (orden == null || (ordenesAutorizados != null && ordenesAutorizados.contains(orden))) {
                continue;
            }
            if (menor == null || orden.longValue() < menor.longValue()) {
                menor = orden;
            }
        }
        return menor;
    }

    /**
     * Error al autorizar un nivel, o nulo si puede.
     *
     * @param nivelesActivos       cuántos niveles activos tiene la empresa
     * @param nivelPendiente       orden del nivel que toca (nulo = ya no falta ninguno)
     * @param usuarioEnNivel       el usuario es del nivel pendiente
     * @param yaAutorizoOtroNivel  el usuario ya autorizó otro nivel de este mismo desembolso
     */
    public static String errorDeAutorizacion(int nivelesActivos, Long nivelPendiente, boolean usuarioEnNivel, boolean yaAutorizoOtroNivel, String nombreNivel) {
        if (nivelesActivos <= 0) {
            return "DESEMBOLSO_SIN_NIVELES: no hay ningún nivel de autorización de desembolso activo; configure al menos uno (con su usuario) antes de autorizar.";
        }
        if (nivelPendiente == null) {
            return "DESEMBOLSO_SIN_NIVEL_PENDIENTE: el desembolso ya pasó todos los niveles.";
        }
        if (!usuarioEnNivel) {
            return "DESEMBOLSO_USUARIO_NO_AUTORIZA_NIVEL: el usuario no está habilitado en el nivel " + nivelPendiente
                + (nombreNivel != null ? " (" + nombreNivel + ")" : "") + ", que es el que toca autorizar.";
        }
        if (yaAutorizoOtroNivel) {
            return "DESEMBOLSO_USUARIO_YA_AUTORIZO: un usuario no autoriza dos niveles del mismo desembolso.";
        }
        return null;
    }

    /** Atajo «Generar y autorizar»: un solo nivel activo y quien arma es de ese nivel. */
    public static boolean atajoGenerarYAutorizar(int nivelesActivos, boolean usuarioEnNivelUno) {
        return nivelesActivos == 1 && usuarioEnNivelUno;
    }

    // ------------------------------------------------------------------ estados del desembolso

    /** Solo EN_PREPARACION se edita: se agregan o quitan préstamos y se cambia la cabecera. */
    public static String errorDeEdicion(int estado) {
        if (estado != EstadoDesembolso.EN_PREPARACION) {
            return "DESEMBOLSO_NO_EDITABLE: el desembolso está " + nombreEstado(estado)
                + "; solo se edita en preparación (si está en autorización, devuélvalo a preparación).";
        }
        return null;
    }

    /** Solo EN_AUTORIZACION se devuelve a preparación (invalida las autorizaciones). */
    public static String errorDeDevolucion(int estado, String motivo) {
        if (estado != EstadoDesembolso.EN_AUTORIZACION) {
            return "DESEMBOLSO_ESTADO: solo se devuelve a preparación un desembolso en autorización; está " + nombreEstado(estado) + ".";
        }
        return errorMotivo(motivo);
    }

    /** Anular: no un desembolso ya anulado; siempre con motivo. */
    public static String errorDeAnulacion(int estado, String motivo) {
        if (estado == EstadoDesembolso.ANULADO) {
            return "DESEMBOLSO_ESTADO: el desembolso ya está anulado.";
        }
        return errorMotivo(motivo);
    }

    /** Retirar un préstamo de un desembolso autorizado: solo AUTORIZADO, con motivo. (En preparación se quita con DELETE.) */
    public static String errorDeRetiro(int estado, String motivo) {
        if (estado != EstadoDesembolso.AUTORIZADO) {
            return "DESEMBOLSO_ESTADO: solo se retira un préstamo de un desembolso autorizado; está " + nombreEstado(estado) + " (en preparación se quita sin acta).";
        }
        return errorMotivo(motivo);
    }

    /**
     * Si la orden de Tesorería permite anularla para anular o retirar: nulo si está viva y sin pagar (POR_APROBAR 0 o REGISTRADO 1) o ya muerta
     * (ANULADA 5 o RECHAZADA 4: no hay nada que anular); error si EN_ARCHIVO (2) o CONFIRMADA (3).
     */
    public static String errorDeOrden(Integer estadoOrden, Long idOrden) {
        if (estadoOrden == null) {
            return null;
        }
        int e = estadoOrden.intValue();
        if (e == EstadoPagoProgramado.EN_ARCHIVO || e == EstadoPagoProgramado.CONFIRMADO) {
            return "DESEMBOLSO_ORDEN_EN_CURSO: la orden " + idOrden + " de Tesorería ya " + (e == EstadoPagoProgramado.CONFIRMADO ? "fue pagada" : "está en un archivo del banco")
                + "; no se puede anular ni retirar desde el desembolso.";
        }
        return null;
    }

    /** ¿La orden hay que anularla en Tesorería? Solo si está viva (0 o 1). */
    public static boolean ordenParaAnular(Integer estadoOrden) {
        return estadoOrden != null && (estadoOrden.intValue() == EstadoPagoProgramado.POR_APROBAR
            || estadoOrden.intValue() == EstadoPagoProgramado.REGISTRADO);
    }

    private static String errorMotivo(String motivo) {
        if (motivo == null || motivo.trim().isEmpty()) {
            return "PARAMETRO_INVALIDO: el motivo es obligatorio.";
        }
        return null;
    }

    public static String nombreEstado(int estado) {
        switch (estado) {
        case EstadoDesembolso.EN_PREPARACION: return "EN_PREPARACION";
        case EstadoDesembolso.EN_AUTORIZACION: return "EN_AUTORIZACION";
        case EstadoDesembolso.AUTORIZADO: return "AUTORIZADO";
        case EstadoDesembolso.ANULADO: return "ANULADO";
        default: return "estado " + estado;
        }
    }

    // ------------------------------------------------------------------ valores

    /** Redondeo al centavo. */
    public static double centavo(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }

    /** El neto recalculado coincide con la foto (al centavo). Si no, DESEMBOLSO_VALOR_CAMBIO. */
    public static boolean mismoNeto(double foto, double actual) {
        return Math.abs(foto - actual) <= TOLERANCIA + 1e-9;
    }
}
