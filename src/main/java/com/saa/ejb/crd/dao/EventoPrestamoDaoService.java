package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.EventoPrestamo;

import jakarta.ejb.Local;

/**
 * Interface DAO para EventoPrestamo (EVPR).
 *
 * @author Sistema SAA
 * @since 2026-08-13
 */
@Local
public interface EventoPrestamoDaoService extends EntityDao<EventoPrestamo> {

    /**
     * Eventos de un préstamo, del más reciente al más antiguo (EVPRCDGO DESC).
     *
     * @param codigoPrestamo Código del préstamo
     * @return Lista de eventos; vacía si no hay o si falla la consulta
     * @throws Throwable Si ocurre un error
     */
    List<EventoPrestamo> selectByPrestamo(Long codigoPrestamo) throws Throwable;

    /**
     * Eventos VIGENTES (estado = 1) de un préstamo con código MAYOR al indicado.
     * Se usa en el reverso para exigir el orden LIFO: no se puede anular un evento si
     * existen operaciones posteriores vigentes sobre el mismo préstamo.
     *
     * @param codigoPrestamo Código del préstamo
     * @param codigoEvento   Código del evento que se pretende anular
     * @return Lista de eventos posteriores vigentes; vacía si no hay
     * @throws Throwable Si ocurre un error
     */
    List<EventoPrestamo> selectVigentesPosterioresByPrestamo(Long codigoPrestamo, Long codigoEvento) throws Throwable;

    /**
     * Eventos VIGENTES (estado = 1) de alguno de {@code idsPrestamo}, con {@code tipoOperacion}
     * en {@code tipos} y {@code fecha} (la EFECTIVA, no la de registro) dentro de
     * {@code [desde, hasta]} — en lote, nunca uno por préstamo. Pólizas de seguro, exclusiones
     * por precancelación/abono a capital ({@code docs/logica-negocio/crd/API-POLIZAS-SEGURO.md}
     * §7).
     *
     * @param idsPrestamo     préstamos a revisar
     * @param tiposOperacion  valores de {@code EVPRTPOO} a incluir (p. ej. "PRECANCELACION",
     *                        "ABONO_CAPITAL")
     * @param desde           fecha efectiva desde (inclusive)
     * @param hasta           fecha efectiva hasta (inclusive)
     * @return eventos encontrados, con el préstamo ya cargado; vacía si algún parámetro de lista
     *         es nulo o vacío
     * @throws Throwable Si ocurre un error
     */
    List<EventoPrestamo> selectByPrestamosYTiposYRango(List<Long> idsPrestamo, List<String> tiposOperacion,
            java.time.LocalDateTime desde, java.time.LocalDateTime hasta) throws Throwable;

    /**
     * S20: el capital que pagaron, en cada evento, los pagos vigentes enlazados a él (PGPR.EVPRCDGO): capital de cuotas (PGPRCPPG) más capital futuro (PGPRSLOT, que en
     * precancelación y abono a capital va con PGPRCPPG = 0). Un evento sin pagos no aparece.
     *
     * @return filas {@code [0] EVPRCDGO, [1] capital}
     */
    List<Object[]> selectCapitalPagadoPorEvento(List<Long> idsEvento) throws Throwable;

    /**
     * S24: el vencimiento de la última cuota que un evento (abono a capital) historizó en CRD.HDTP: las cuotas pendientes de ANTES del abono. Un evento sin cuotas historizadas no aparece.
     *
     * @return filas {@code [0] EVPRCDGO, [1] MAX(DTPRFCVN)}
     */
    List<Object[]> selectUltimaCuotaHistorizadaPorEvento(List<Long> idsEvento) throws Throwable;
}
