package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import jakarta.ejb.Local;

/**
 * Orden de desembolso por acta (crd/DISENO-ORDEN-DESEMBOLSO-POR-ACTA.md): arma, edita, autoriza por niveles, devuelve, anula y retira desembolsos, y da las
 * lecturas de la pantalla y los datos del acta. Sin propiedad: siempre activa. Los errores de negocio salen como {@code IncomeException} con
 * «CODIGO: texto». El contrato JSON está en crd/API-ORDEN-DESEMBOLSO.md.
 */
@Local
public interface DesembolsoActaService {

    // ------------------------------------------------------------------ lecturas

    /** Préstamos por desembolsar (§4), uno por fila, con cómo se aprobó. Filtros opcionales: tipo de préstamo y operación (NUEVO o NOVACION). */
    List<Map<String, Object>> porDesembolsar(Long idEmpresa, Long idTipoPrestamo, String operacion) throws Throwable;

    /** Aprobados a los que solo les falta el pagaré firmado (pestaña de solo lectura). */
    List<Map<String, Object>> sinPagare(Long idEmpresa) throws Throwable;

    /**
     * Aprobados que generan orden (nuevo o novación), sin orden viva y fuera de un desembolso vigente, que NO pasan la regla por algo distinto de
     * «falta pagaré» (por ejemplo una novación que sustitución no puede calcular). Misma fila que {@link #porDesembolsar} más {@code motivos}.
     */
    List<Map<String, Object>> observados(Long idEmpresa) throws Throwable;

    /** Desembolsos con filtros opcionales: estado y fecha de creación (yyyy-MM-dd, ambas inclusive). */
    List<Map<String, Object>> listar(Long idEmpresa, Long estado, LocalDate desde, LocalDate hasta) throws Throwable;

    /** Cabecera, préstamos con el estado de su orden, autorizaciones, niveles y nivel pendiente. */
    Map<String, Object> detalle(Long idDesembolso) throws Throwable;

    /** Historia del préstamo en desembolsos (incluye retirados y rechazados). */
    List<Map<String, Object>> porPrestamo(Long idPrestamo) throws Throwable;

    /** Control de cuánto se desembolsa: por tipo, operación, mes y desembolso, más lo que está por desembolsar y pendiente de pagar en Tesorería. */
    Map<String, Object> resumen(Long idEmpresa, LocalDate desde, LocalDate hasta) throws Throwable;

    /** Datos para imprimir el acta (parámetros y filas del reporte RPRT_ACTA_DSMB). */
    Map<String, Object> datosActa(Long idDesembolso) throws Throwable;

    /** El acta en PDF (RPRT_ACTA_DSMB): borrador en estados 1 y 2, anulado con su motivo en el 4, retirados y rechazados tachados con su motivo. */
    byte[] acta(Long idDesembolso) throws Throwable;

    // ------------------------------------------------------------------ escrituras

    /** Arma el desembolso en preparación con su número; valida cada préstamo con la regla §4 y guarda la foto de sus valores. */
    Map<String, Object> armar(String usuario, Long idEmpresa, LocalDate fechaProgramada, String observacion, List<Long> idsPrestamo) throws Throwable;

    /** Armar + autorizar en una sola transacción: solo si hay un único nivel activo y quien arma es de ese nivel. */
    Map<String, Object> generarYAutorizar(String usuario, Long idEmpresa, LocalDate fechaProgramada, String observacion, List<Long> idsPrestamo,
            String observacionAutorizacion, LocalDate fechaContable) throws Throwable;

    /** Agrega préstamos a un desembolso en preparación. */
    Map<String, Object> agregarPrestamos(Long idDesembolso, String usuario, List<Long> idsPrestamo) throws Throwable;

    /** Quita un préstamo de un desembolso en preparación (queda retirado con motivo «Quitado en preparación»). */
    Map<String, Object> quitarPrestamo(Long idDesembolso, Long idPrestamo, String usuario) throws Throwable;

    /** Cambia la fecha programada y la observación de un desembolso en preparación. */
    Map<String, Object> actualizar(Long idDesembolso, String usuario, LocalDate fechaProgramada, String observacion) throws Throwable;

    /** Autoriza el nivel que toca; en el último nivel crea las órdenes de Tesorería, todo o nada. */
    Map<String, Object> autorizar(Long idDesembolso, String usuario, String observacion, LocalDate fechaContable) throws Throwable;

    /** Devuelve a preparación un desembolso en autorización; invalida las autorizaciones. */
    Map<String, Object> devolver(Long idDesembolso, String usuario, String motivo) throws Throwable;

    /** Anula el desembolso; si ya estaba autorizado, anula sus órdenes vivas en Tesorería (ninguna EN_ARCHIVO ni CONFIRMADA). */
    Map<String, Object> anular(Long idDesembolso, String usuario, String motivo) throws Throwable;

    /** Retira un préstamo de un desembolso autorizado: anula su orden (si está viva) y el préstamo vuelve a por desembolsar. */
    Map<String, Object> retirar(Long idDesembolso, Long idPrestamo, String usuario, String motivo) throws Throwable;

    /**
     * Gancho de Tesorería (PagoProgramadoServiceImpl): una orden de desembolso se anuló, la rechazó el banco o se reversó, sin quedar pagada. Si tiene fila
     * vigente en DSPR la pasa a 3 con el motivo; si el préstamo quedó APROBADO y apuntaba a esa orden, limpia PRSTIDPG (también para préstamos viejos, sin fila
     * en DSPR) para que pueda entrar a un desembolso. No hace nada con otro origen.
     */
    void alTerminarOrdenSinPagar(Long idOrden, Long idPrestamo, String motivo) throws Throwable;

    /** Número de desembolso de cada orden de Tesorería (id de orden -> «DES-001-2026»), para la bandeja /pgtr/porAprobar. Solo las que tienen fila vigente o retirada en DSPR. */
    Map<Long, String> numerosPorOrden(List<Long> idsOrden) throws Throwable;
}
