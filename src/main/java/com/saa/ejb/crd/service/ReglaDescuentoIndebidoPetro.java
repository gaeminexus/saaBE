package com.saa.ejb.crd.service;

import com.saa.rubros.CrdLineaAsiento;
import com.saa.rubros.CrdTipoMovimientoAporte;

/**
 * D18 (P3-e1, corregido en P5, 2026-11-29): destino de una fila de la carga Petro/ARCH que el usuario confirma a mano.
 *
 * <p>Dos CAUSAS (qué pasó): {@link #DESCUENTO_INDEBIDO} (Petro descontó lo que no correspondía) y {@link #PAGO_DE_MAS}
 * (el partícipe pagó de más). Las dos tienen las mismas tres FORMAS de destino, que Crédito elige al marcar:</p>
 * <ul>
 * <li>{@link #DEVOLUCION}: D puente del producto / H línea 61 de la plantilla 21 (2.3.01.15.04 DEVOLUCIÓN POR COBRO EN EXCESO
 * PARTÍCIPES), más la orden de pago en Tesorería. Es la misma cuenta para las dos causas. <b>Es la única forma con la propiedad
 * {@code saa.petro.descuentoIndebido.tresDestinos} apagada.</b></li>
 * <li>{@link #SIGUIENTE_CUOTA}: el motor de pagos aplica el valor al préstamo del partícipe; asiento propio D puente / H los
 * componentes del PGPR por la plantilla.</li>
 * <li>{@link #APORTE}: un APRT sin devengo del tipo elegido (9 jubilación o 11 cesantía) que el partícipe tenga; D puente / H
 * línea del tipo (50 / 51).</li>
 * </ul>
 * La puente es la de APORTES (aux1 3) si la fila es del producto de aportes, y la de PRÉSTAMOS (aux1 4) si es una cuota. Las
 * cuentas salen de la plantilla, nunca del código. El valor no puede pasar de lo que quedó SIN APLICAR en la fila (lo descontado
 * menos lo ya aplicado). Propiedad {@code saa.petro.descuentoIndebido} apagada por defecto: sin ella el servicio no lista ni marca.
 *
 * <p>Corrige la versión anterior (P3-e1): el pago de más iba D 1.4.90.15.09 (una cuenta por cobrar) / H puente, al revés de lo
 * que corresponde (es un pasivo con el partícipe), y las líneas 62/63 de la plantilla ya no se usan.</p>
 */
public final class ReglaDescuentoIndebidoPetro {

    public static final String PROPIEDAD = "saa.petro.descuentoIndebido";
    /** Habilita siguiente cuota y aportes además de devolución. Apagada: solo devolución. */
    public static final String PROPIEDAD_TRES_DESTINOS = "saa.petro.descuentoIndebido.tresDestinos";

    public static final String DESCUENTO_INDEBIDO = "DESCUENTO_INDEBIDO";
    public static final String PAGO_DE_MAS = "PAGO_DE_MAS";

    public static final String DEVOLUCION = "DEVOLUCION";
    public static final String SIGUIENTE_CUOTA = "SIGUIENTE_CUOTA";
    public static final String APORTE = "APORTE";

    /** Código de Petro del producto de aportes (el resto de productos son cuotas de préstamo). */
    public static final String PRODUCTO_APORTES = "AH";

    private static final long TIPO_APORTE_JUBILACION = 9L;
    private static final long TIPO_APORTE_CESANTIA = 11L;

    private ReglaDescuentoIndebidoPetro() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    public static boolean tresDestinosActiva() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD_TRES_DESTINOS, "false").trim());
    }

    /** ¿La causa es una de las dos válidas? */
    public static boolean causaValida(String causa) {
        return DESCUENTO_INDEBIDO.equals(causa) || PAGO_DE_MAS.equals(causa);
    }

    /** Forma efectiva: sin forma, devolución (lo que había antes de los tres destinos). */
    public static String formaEfectiva(String forma) {
        return forma == null || forma.trim().isEmpty() ? DEVOLUCION : forma.trim();
    }

    public static boolean formaValida(String forma) {
        return DEVOLUCION.equals(forma) || SIGUIENTE_CUOTA.equals(forma) || APORTE.equals(forma);
    }

    /** ¿La fila es del producto de aportes? */
    public static boolean esAporte(String codigoProducto) {
        return codigoProducto != null && PRODUCTO_APORTES.equalsIgnoreCase(codigoProducto.trim());
    }

    /** Línea (aux1) de la puente del producto de la fila. */
    public static int lineaPuente(String codigoProducto) {
        return esAporte(codigoProducto) ? CrdLineaAsiento.APORTES_POR_APLICAR : CrdLineaAsiento.PRESTAMOS_POR_APLICAR;
    }

    /** Línea (aux1) de la contrapartida de la devolución: la 61 (2.3.01.15.04), igual para las dos causas. */
    public static int lineaDevolucion() {
        return CrdLineaAsiento.DEVOLUCION_DESCUENTO_PARTICIPE;
    }

    /** Lo que quedó sin aplicar en la fila: descontado menos lo aplicado (préstamos + aportes + devuelto), a centavos y sin negativos. */
    public static double saldoSinAplicar(Double totalDescontado, double aplicadoPrestamos, double aplicadoAportes, double devuelto) {
        double total = totalDescontado != null ? totalDescontado : 0.0;
        // R1130e: lo aplicado nunca resta negativo (un contra-movimiento no "desaplica" mas alla de cero) y el tope es lo descontado.
        double aplicado = Math.max(0.0, aplicadoPrestamos) + Math.max(0.0, aplicadoAportes) + Math.max(0.0, devuelto);
        double saldo = Math.round((total - aplicado) * 100.0) / 100.0;
        saldo = Math.min(saldo, Math.round(total * 100.0) / 100.0);
        return saldo > 0.0 ? saldo : 0.0;
    }

    /** ¿Se puede anular la marca? Solo la devolución, y solo si su orden de pago no está pagada. */
    public static boolean esAnulable(String forma, boolean ordenPagada) {
        return DEVOLUCION.equals(formaEfectiva(forma)) && !ordenPagada;
    }

    /**
     * Error de la solicitud de marca, o {@code null} si es válida. {@code sinAplicar} es lo que quedó sin aplicar en la fila;
     * {@code tipoAporte} solo cuenta con la forma APORTE.
     */
    public static String errorDeMarca(String causa, String forma, Double valor, Double sinAplicar, String motivo, String usuario,
            boolean yaMarcada, Long tipoAporte) {
        return errorDeMarca(causa, forma, valor, sinAplicar, motivo, usuario, yaMarcada, tipoAporte, false);
    }

    /**
     * Igual, con {@code tipoExcedente = true} cuando el tipo de aporte es el «EXCEDENTE DE DESGRAVAMEN POR ENTREGAR» de un fallecido
     * (DISENO-FALLECIMIENTO-PARTICIPE.md §1.3, saa.crd.fallecimiento.devolverPostDeceso): la forma APORTE lo admite además del 9 y el 11.
     * Con {@code false} es exactamente la regla de siempre.
     */
    public static String errorDeMarca(String causa, String forma, Double valor, Double sinAplicar, String motivo, String usuario,
            boolean yaMarcada, Long tipoAporte, boolean tipoExcedente) {
        if (!activa()) {
            return "DESCUENTO_INDEBIDO_NO_HABILITADO: el destino de descuento indebido / pago de más está apagado (" + PROPIEDAD + ").";
        }
        if (!causaValida(causa)) {
            return "destino debe ser " + DESCUENTO_INDEBIDO + " o " + PAGO_DE_MAS + ".";
        }
        String f = formaEfectiva(forma);
        if (!formaValida(f)) {
            return "forma debe ser " + DEVOLUCION + ", " + SIGUIENTE_CUOTA + " o " + APORTE + ".";
        }
        if (!DEVOLUCION.equals(f) && !tresDestinosActiva()) {
            return "TRES_DESTINOS_NO_HABILITADO: solo se admite la forma " + DEVOLUCION + " (" + PROPIEDAD_TRES_DESTINOS + " apagada).";
        }
        if (APORTE.equals(f)) {
            if (!tipoExcedente && (tipoAporte == null || (tipoAporte.longValue() != TIPO_APORTE_JUBILACION && tipoAporte.longValue() != TIPO_APORTE_CESANTIA))) {
                return "tipoAporte debe ser 9 (jubilación) u 11 (cesantía) con la forma " + APORTE + ".";
            }
        } else if (tipoAporte != null) {
            return "tipoAporte solo va con la forma " + APORTE + ".";
        }
        if (usuario == null || usuario.trim().isEmpty()) {
            return "usuario es obligatorio.";
        }
        if (motivo == null || motivo.trim().isEmpty()) {
            return "motivo es obligatorio.";
        }
        if (valor == null || valor <= 0.0) {
            return "valor debe ser mayor que cero.";
        }
        if (sinAplicar == null || valor > sinAplicar + 0.005) {
            return "valor (" + valor + ") no puede superar lo que quedó sin aplicar en la fila (" + sinAplicar + ").";
        }
        if (yaMarcada) {
            return "la fila ya tiene destino confirmado; no se vuelve a marcar (anule la marca primero).";
        }
        return null;
    }

    /**
     * ¿La fila es candidata a listarse? Con algo descontado y (algo sin aplicar, o novedades de carga / financieras). No depende de
     * CRD.PXCA.PRSTCDGO (vacío en la base real salvo en filas ARCH): el sin aplicar sale de lo que la aplicación realmente hizo con
     * la carga (PGPR, APRT y DSSB del partícipe y producto de la fila).
     */
    public static boolean esCandidata(Double totalDescontado, double sinAplicar, Long novedadesCarga, Long novedadesFinancieras) {
        boolean descontada = totalDescontado != null && totalDescontado > 0.005;
        boolean conNovedad = (novedadesCarga != null && novedadesCarga > 0L) || (novedadesFinancieras != null && novedadesFinancieras > 0L);
        return descontada && (sinAplicar > 0.005 || conNovedad);
    }

    /**
     * ¿Un pago de préstamo de la carga es de esta fila? La aplicación enlaza la fila con sus pagos por (partícipe, producto), no por
     * PXCA.PRSTCDGO: busca los préstamos del partícipe del producto de la fila. Si la fila SÍ trae préstamo (filas ARCH), solo cuenta ese.
     */
    public static boolean pagoEsDeLaFila(Long idEntidadPago, Long idProductoPago, Long idPrestamoPago, Long idEntidadFila,
            java.util.Set<Long> idsProductoFila, Long idPrestamoFila) {
        if (idPrestamoFila != null) {
            return idPrestamoFila.equals(idPrestamoPago);
        }
        return idEntidadFila != null && idEntidadFila.equals(idEntidadPago) && idProductoPago != null
            && idsProductoFila != null && idsProductoFila.contains(idProductoPago);
    }

    /** Codigo de Petro del seguro de incendio: su fila se aplica como seguro dentro de los pagos del prestamo (PGPR.valorSeguroIncendio). */
    public static final String CODIGO_SEGURO = "HS";

    public static boolean esSeguro(String codigoPetroProducto) {
        return codigoPetroProducto != null && CODIGO_SEGURO.equalsIgnoreCase(codigoPetroProducto.trim());
    }

    /**
     * R1130e: lo que un pago vigente aporta a lo aplicado de la fila. Fila de seguro (HS): solo su seguro de incendio. Fila de prestamo:
     * el pago sin el seguro (que pertenece a la fila HS). Un pago anulado o de valor no positivo no cuenta (es un contra-movimiento).
     */
    public static double aplicadoDelPago(boolean filaSeguro, Double valor, Double seguroIncendio, Long anulado) {
        if (anulado != null && anulado.longValue() == 1L) {
            return 0.0;
        }
        double v = valor != null ? valor : 0.0;
        double hs = seguroIncendio != null ? seguroIncendio : 0.0;
        double r = filaSeguro ? hs : v - hs;
        return r > 0.0 ? r : 0.0;
    }

    /** R1130e: un aporte cuenta como aplicado solo si es positivo, no esta inactivo y no es un reverso (neto: lo reversado no cuenta). */
    public static boolean aporteCuenta(Double valor, boolean inactivo, Long tipoMovimiento) {
        return valor != null && valor > 0.0 && !inactivo
            && !(tipoMovimiento != null && tipoMovimiento.intValue() == CrdTipoMovimientoAporte.REVERSO);
    }

    /** R1130e: una linea de asiento con debe y haber en cero no se genera. */
    public static boolean lineaConValor(Double debe, Double haber) {
        return Math.abs(debe != null ? debe : 0.0) >= 0.005 || Math.abs(haber != null ? haber : 0.0) >= 0.005;
    }

    /** R1130e: el asiento de siguiente cuota cuadra y tiene lineas; {@code null} si esta bien. */
    public static String errorDeCuadre(double valorAplicado, double totalHaber, int lineasConValor) {
        if (lineasConValor == 0 || totalHaber < 0.005) {
            return "El pago no produjo ninguna línea contable con valor: no se puede generar el asiento.";
        }
        if (Math.abs(valorAplicado - totalHaber) > 0.01) {
            return "El asiento no cuadra: se aplicaron $" + String.format(java.util.Locale.ROOT, "%.2f", valorAplicado)
                + " y las líneas contables suman $" + String.format(java.util.Locale.ROOT, "%.2f", totalHaber) + ".";
        }
        return null;
    }
}
