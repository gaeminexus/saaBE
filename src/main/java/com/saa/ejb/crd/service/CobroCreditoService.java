package com.saa.ejb.crd.service;

import java.time.LocalDate;
import java.util.List;

import com.saa.ejb.crd.service.dto.FilaBandejaAprobacion;
import com.saa.ejb.crd.service.dto.FilaSeguimientoCobro;
import com.saa.ejb.crd.service.dto.ResultadoProcesoCobro;
import com.saa.ejb.crd.service.dto.ResultadoRegistroCobro;
import com.saa.ejb.crd.service.dto.SolicitudEdicionCobro;
import com.saa.ejb.crd.service.dto.SolicitudRegistroCobro;
import com.saa.model.crd.CobroCredito;

import jakarta.ejb.Local;

/**
 * Autorización de contabilidad para cobros individuales (CRD.CBCR/DCBC). Tres pasos,
 * mismo comportamiento que la carga Petro:
 *
 * <pre>
 *   1. REGISTRO (crédito)     — este servicio. Guarda la INTENCIÓN con su respaldo
 *                                digitalizado y arma el asiento TRANSITORIO. No toca
 *                                ni un préstamo ni un aporte.
 *   2. APROBACIÓN (contabilidad) — fase 3.
 *   3. PROCESO (crédito)      — fase 4. Reconstruye la Solicitud correspondiente y
 *                                llama al método del motor de pago que ya existe.
 * </pre>
 *
 * Ver {@code docs/logica-negocio/crd/sql/DDL-COBROS-APROBACION-CONTABILIDAD.sql}.
 *
 * @author Sistema SAA
 * @since 2026-08-29
 */
@Local
public interface CobroCreditoService {

    /**
     * Registra un cobro pendiente de aprobación de contabilidad (paso 1).
     *
     * Valida respaldo obligatorio, cuenta bancaria obligatoria, montos mayores a cero
     * (total y cada línea, y que cuadren entre sí), que la entidad exista, que el tipo
     * de operación sea uno de {@link com.saa.rubros.CrdTipoOperacionCobro}, y que todos
     * los préstamos del detalle sean de la entidad que paga.
     *
     * Con la contabilidad de CRD activa (rubro 237) arma el asiento transitorio:
     * D cuenta contable de la cuenta bancaria elegida → H 2.3.01.15.01, plantilla
     * alterno 19 (la misma de Petro). Con la contabilidad apagada el cobro se registra
     * igual, sin asiento — mismo criterio que el resto de CRD.
     *
     * NO se toca ningún préstamo ni aporte: eso ocurre recién en el PROCESO (fase 4).
     *
     * @param solicitud  : Datos del cobro y su detalle por préstamo
     * @return           : El cobro creado, en estado REGISTRADO
     * @throws Throwable : Si alguna validación falla, o hay un error al generar el asiento
     */
    ResultadoRegistroCobro registrarCobro(SolicitudRegistroCobro solicitud) throws Throwable;

    /**
     * Aprueba un cobro registrado (paso 2, lado contabilidad). Solo válido desde
     * {@link com.saa.rubros.CrdEstadoCobro#REGISTRADO}. No genera asiento ni toca préstamos
     * ni aportes: eso ocurre en el PROCESO (fase 4).
     *
     * @param idCobro    : Código del cobro
     * @param usuario    : Usuario de contabilidad que aprueba
     * @return           : El cobro actualizado, en estado APROBADO
     * @throws Throwable : Si el cobro no existe o no está en estado REGISTRADO
     */
    CobroCredito aprobarCobro(Long idCobro, String usuario) throws Throwable;

    /**
     * Rechaza un cobro con motivo obligatorio. Válido desde REGISTRADO o desde APROBADO
     * (mientras no esté PROCESADO) — la comprobación del estado ocurre dentro de la misma
     * transacción que el cambio, para que no haya carrera con un PROCESO simultáneo.
     *
     * @param idCobro    : Código del cobro
     * @param usuario    : Usuario de contabilidad que rechaza
     * @param motivo     : Motivo del rechazo. Obligatorio; sobreescribe el motivo de un
     *                     rechazo anterior si lo hubiera (no hay historial de rechazos
     *                     sucesivos, es deliberado — ver el DDL).
     * @return           : El cobro actualizado, en estado RECHAZADO
     * @throws Throwable : Si el cobro no existe, el motivo viene vacío, o el estado no
     *                     admite el rechazo (ya PROCESADO, o ya RECHAZADO)
     */
    CobroCredito rechazarCobro(Long idCobro, String usuario, String motivo) throws Throwable;

    /**
     * Reenvía un cobro RECHAZADO de vuelta a REGISTRADO. Es el MISMO registro (no crea uno
     * nuevo): la huella del último rechazo (usuario/fecha/motivo) queda visible hasta el
     * próximo rechazo, que la sobreescribe.
     *
     * ⚠️ RETIRADO 2026-08-29 en favor de {@link #editarYReenviarCobro} — se fusionaron en un
     * solo método porque los cuatro motivos reales de rechazo (respaldo que no sirve, monto
     * que no coincide, cuenta equivocada, depósito que nunca llegó) O requieren corregir algo,
     * O requieren anular ({@link #anularCobro}); un reenvío que solo cambia el estado sin
     * corregir nada no tiene caso de uso real y el cobro solo rebotaría de nuevo.
     */

    /**
     * Corrige un cobro RECHAZADO y lo reenvía a REGISTRADO en el mismo acto — DECISIÓN: se
     * unificó editar + reenviar en un solo método (no dos), porque un cobro corregido pero
     * todavía RECHAZADO no tiene ningún sentido de negocio como estado intermedio visible: la
     * corrección solo importa si va a volver a la bandeja.
     *
     * Solo desde RECHAZADO — nunca sobre REGISTRADO (esperando aprobación), APROBADO ni
     * PROCESADO. Se puede corregir TODO: cuenta bancaria, referencia, respaldo, valor y el
     * detalle completo (se reemplaza entero: las líneas viejas nunca tuvieron
     * EventoPrestamo/PagoAporte porque el cobro nunca se procesó, así que no hay nada que
     * preservar). La entidad y el tipo de operación NO cambian.
     *
     * Si el valor o la cuenta bancaria cambian, el asiento transitorio se REHACE: se anula el
     * anterior con motivo (queda su rastro en CNT.ASNT) y se genera uno nuevo, que reemplaza a
     * {@code CBCRASN1}. Si solo cambian referencia, observación o respaldo, el asiento
     * existente NO se toca. Todo en una sola transacción — si falla la regeneración del
     * asiento, no queda un cobro editado con el asiento viejo.
     *
     * @param idCobro    : Código del cobro
     * @param usuario    : Usuario de crédito que corrige y reenvía
     * @param correccion : Datos corregidos (todos los campos que trae SolicitudRegistroCobro
     *                     salvo entidad y tipo de operación)
     * @return           : El cobro actualizado, en estado REGISTRADO
     * @throws Throwable : Si el cobro no existe, no está en estado RECHAZADO, o la corrección
     *                     no pasa las mismas validaciones que un registro nuevo
     */
    CobroCredito editarYReenviarCobro(Long idCobro, String usuario, SolicitudEdicionCobro correccion)
            throws Throwable;

    /**
     * Anula un cobro porque el depósito NUNCA llegó al banco — no es un caso de "corregir y
     * reenviar": no hubo cobro. Reversa el asiento transitorio si existía (con motivo, vía
     * {@code AsientoService.anulaAsiento}), porque el DEBE al banco nunca debió registrarse.
     *
     * Válido desde REGISTRADO, APROBADO o RECHAZADO. Nunca desde PROCESADO en
     * {@code PAGO_CUOTA}, {@code ABONO_CAPITAL} o {@code PRECANCELACION}: ahí un evento es un
     * préstamo, y deshacerlo es {@code anularOperacion}, un camino distinto que ya existe y no
     * hace falta duplicar.
     *
     * ⚠️ EXCEPCIÓN — {@code PAGO_MULTIPLE}, {@code REGISTRO_APORTE} y {@code COBRO_MIXTO} SÍ
     * admiten anular un cobro PROCESADO (defecto de producción del 2026-08-30: "un depósito =
     * un cobro = una aprobación = un reverso"). El criterio no es "una línea o varias" sino si
     * el tipo tiene una única herramienta externa de un-solo-evento que le sirva:
     * {@code PAGO_MULTIPLE}/{@code COBRO_MIXTO} generan VARIOS {@code EventoPrestamo}
     * (y COBRO_MIXTO además aportes) y {@code anularOperacion} solo toma uno;
     * {@code REGISTRO_APORTE} no genera NINGÚN {@code EventoPrestamo} — no hay a dónde
     * redirigir. Este método revierte TODAS las líneas del detalle en la MISMA transacción:
     * préstamos vía {@code ProcesoPagoPrestamoService#anularOperacion} (una llamada por línea,
     * ese método NO se toca) y aportes vía {@link AporteService#reversarAporte} (fila
     * negativa con {@code tipoMovimiento = REVERSO(5)} — ese valor del rubro 235 existía sin
     * ningún consumidor; ahora lo tiene, no darlo de nuevo por muerto). Todo o nada: si
     * cualquier línea falla, el contenedor revierte el resto — y el mensaje de error identifica
     * la línea/préstamo/aporte que lo bloqueó (típico: {@code ERR_EVENTO_POSTERIOR_VIGENTE},
     * porque ESE préstamo recibió otra operación después de este cobro y hay que anular esa
     * primero), no un error genérico sobre el cobro completo.
     *
     * Lo ejecuta CRÉDITO (decisión del usuario 2026-08-29): contabilidad detecta el problema
     * y lo dice por escrito rechazando con el motivo correspondiente; crédito, al ver que no
     * hay nada que corregir, anula. El control cruzado no se pierde porque crédito no anula
     * por su cuenta — anula porque contabilidad se lo señaló, y ese motivo queda registrado.
     *
     * @param idCobro    : Código del cobro
     * @param usuario    : Usuario de crédito que anula
     * @param motivo     : Motivo de la anulación. Obligatorio.
     * @return           : El cobro actualizado, en estado ANULADO
     * @throws Throwable : Si el cobro no existe, el motivo viene vacío, si el estado es
     *                     PROCESADO en PAGO_CUOTA/ABONO_CAPITAL/PRECANCELACION (o ya ANULADO),
     *                     o si alguna línea rechaza su reverso (mensaje identifica cuál)
     */
    CobroCredito anularCobro(Long idCobro, String usuario, String motivo) throws Throwable;

    /**
     * Reversa el PROCESO de un cobro — a diferencia de {@link #anularCobro}, acá el depósito
     * SÍ llegó al banco y se aplicó mal; el cobro vuelve a {@link com.saa.rubros.CrdEstadoCobro
     * #APROBADO}, no a un estado terminal, para poder reprocesarse. Contrato completo:
     * {@code docs/logica-negocio/crd/API-REVERSO-COBRO-CREDITO.md}.
     *
     * <table border="1">
     * <caption>Anular vs. reversar</caption>
     * <tr><th></th><th>Anular ({@link #anularCobro})</th><th>Reversar (este método)</th></tr>
     * <tr><td>Qué pasó</td><td>El depósito NUNCA llegó al banco</td>
     *     <td>El depósito SÍ llegó, se aplicó mal</td></tr>
     * <tr><td>Estado final</td><td>ANULADO (5), terminal</td><td>APROBADO (2), reprocesable</td></tr>
     * <tr><td>Asiento transitorio</td><td>Se anula y no vuelve</td>
     *     <td>Se anula Y SE REGENERA</td></tr>
     * <tr><td>Detalle del cobro</td><td>Queda como está, muerto</td>
     *     <td>Se DESENGANCHA de sus eventos</td></tr>
     * </table>
     *
     * Siete pasos, todos en la MISMA transacción (todo o nada): (1) validar estado/motivo/tipo;
     * (2) reversar todas las líneas del detalle ({@link #anularCobro}'s bucle, compartido);
     * (3) borrar la distribución de bandas ({@code DsbnOrigen.COBRO_INDIVIDUAL}); (4) anular
     * los asientos de reparto y definitivo, dejando sus FK en {@code null}; (5) anular el
     * asiento transitorio y REGENERARLO (con la guarda de
     * {@link ConfiguracionContabilidadService#contabilidadActiva()} — si está apagada el cobro
     * queda sin transitorio, igual que al registrar); (6) desenganchar cada línea de su
     * {@code EventoPrestamo}/{@code PagoAporte}, para que un reproceso no escriba encima de un
     * evento anulado; (7) sellar {@code usuarioReverso}/{@code fechaReverso}/{@code
     * motivoReverso}, incrementar {@code numeroReversos}, y volver a APROBADO —
     * {@code usuarioAprobacion}/{@code fechaAprobacion} NO se tocan: la aprobación original
     * sigue siendo válida y es lo que habilita reprocesar sin que contabilidad apruebe de nuevo.
     *
     * ⚠️ El asiento transitorio nuevo lleva la fecha de HOY, no la del depósito original. Si el
     * período contable del asiento original ya está MAYORIZADO, la regeneración del paso 5
     * falla fuerte (mismo control que ya hace {@code AsientoService#saveSingle}) y toda la
     * transacción se revierte — no queda nada a medias.
     *
     * ⛔ {@code ACUERDO_CONDONACION} queda FUERA a propósito: su reverso exigiría reabrir un
     * acuerdo anulado, y esa operación inversa no existe. Se rechaza explícitamente.
     *
     * @param idCobro    : Código del cobro
     * @param usuario    : Usuario de crédito que reversa
     * @param motivo     : Motivo del reverso. Obligatorio.
     * @return           : El cobro actualizado, en estado APROBADO
     * @throws Throwable : Si el cobro no existe, el motivo viene vacío, el estado no es
     *                     PROCESADO, el tipo es ACUERDO_CONDONACION, o alguna línea rechaza su
     *                     reverso (mensaje identifica cuál)
     */
    CobroCredito reversarProceso(Long idCobro, String usuario, String motivo) throws Throwable;

    /**
     * Bandeja combinada de aprobación de contabilidad: cobros individuales REGISTRADOS +
     * cargas Petro pendientes del paso 1 (confirmación de recepción), sin modelo común.
     * Es de solo lectura — cada fila trae su tipo para que la pantalla despache al endpoint
     * correcto de cada uno (este mismo REST para cobros, {@code CobroPetroContableService}
     * para cargas Petro).
     *
     * @return           : Filas ordenadas por fecha de registro ascendente (FIFO); VACÍA
     *                     si no hay nada pendiente
     * @throws Throwable : Excepcion
     */
    List<FilaBandejaAprobacion> bandejaAprobacion() throws Throwable;

    /**
     * Destino elegible del excedente: los tipos de aporte (11 cesantía y 9 jubilación) que el partícipe tiene y a los que se puede
     * mandar un excedente sin devengo. Con la propiedad {@code saa.cobros.destinoExcedente} apagada, lista vacía.
     *
     * @return filas {@code {idTipoAporte, nombre}}
     */
    List<java.util.Map<String, Object>> tiposAporteExcedente(Long idEntidad) throws Throwable;

    /**
     * PROCESO (paso 3): reconstruye la Solicitud correspondiente desde CRD.CBCR/DCBC según
     * {@link com.saa.rubros.CrdTipoOperacionCobro} y llama al método del motor de pago que ya
     * existe — {@code pagarCuota}, {@code pagarMultiplesCuotas}, el abono a capital, la
     * precancelación o el registro manual de aportes — exactamente como se llama hoy. Recién
     * acá se afectan préstamos y aportes.
     *
     * Solo válido desde {@link com.saa.rubros.CrdEstadoCobro#APROBADO}, con la comprobación de
     * estado dentro de la misma transacción que el cambio.
     *
     * PRECANCELACION es la única excepción con manejo especial: si el monto registrado ya no
     * coincide con el valor de precancelación recalculado al momento de procesar (el préstamo
     * cambió entre el registro y el proceso), el cobro se RECHAZA automáticamente con un
     * motivo generado por el sistema, en vez de fallar — no se llama al motor. Las otras 4
     * operaciones se reproducen tal cual y el motor valida solo: si el motor lanza, el proceso
     * entero se revierte (todo o nada) y el cobro queda como estaba (APROBADO), nunca a medias.
     *
     * NOTA: este método aún NO genera el asiento definitivo (CBCRASN2) — ver la pregunta
     * pendiente al árbitro sobre la clasificación contable antes de construirlo.
     *
     * @param idCobro    : Código del cobro
     * @param usuario    : Usuario de crédito que procesa
     * @return           : Resultado con el estado final (PROCESADO, o RECHAZADO si hubo
     *                     rechazo automático por staleness de precancelación)
     * @throws Throwable : Si el cobro no existe, no está en estado APROBADO, o el motor de
     *                     pago rechaza la operación (todo o nada: nada queda aplicado)
     */
    ResultadoProcesoCobro procesarCobro(Long idCobro, String usuario) throws Throwable;

    /**
     * Igual que {@link #procesarCobro(Long, String)}, con el modo re-proceso de un mes pasado
     * (D-019 en el motor de cobros, 2026-10-28 — docs/logica-negocio/crd/API-REPROCESO-COBRO-FECHA-PASADA.md).
     *
     * <p>Con {@code reproceso = true}: exige que la fecha de pago y la de afectación del cobro caigan
     * en un mes ANTERIOR al mes en curso, que el período contable de la fecha de afectación siga
     * abierto y que el tipo de operación tenga préstamo (PAGO_CUOTA, PAGO_MULTIPLE, ABONO_CAPITAL,
     * PRECANCELACION, COBRO_MIXTO). Antes de llamar al motor, cada préstamo del cobro se evalúa
     * VIGENTE AL CORTE (último día del mes de la fecha de pago): si hoy está cancelado y al corte
     * estaba vigente, se reabre (D-019); en cualquier caso, las cuotas de ese mes saldadas sin pago
     * vigente vuelven a pendiente (D-019 ampliada). Un préstamo que no estaba vigente al corte
     * rechaza el proceso ({@code PRESTAMO_NO_VIGENTE_AL_CORTE}) sin tocar nada. Después el cobro
     * se aplica exactamente como en el proceso normal.</p>
     *
     * <p>Con {@code reproceso = false} es exactamente {@link #procesarCobro(Long, String)}.</p>
     */
    ResultadoProcesoCobro procesarCobro(Long idCobro, String usuario, boolean reproceso) throws Throwable;

    /**
     * Igual que {@link #procesarCobro(Long, String, boolean)} con la omisión explícita del control de cobro duplicado
     * (c45-1, lote 6): si algún préstamo del cobro ya tiene un evento vigente suelto de la misma fecha y valor, con
     * {@code omitirControlDuplicado = true} y un {@code motivoOmision} no vacío el cobro se procesa igual y la omisión queda
     * en la observación del cobro y en la huella de cada préstamo, con el marcador {@code [OMISION-COBRO-DUPLICADO]}. Sin la
     * omisión (false/null) es exactamente la versión de tres argumentos. Contrato:
     * docs/logica-negocio/crd/API-OMISION-COBRO-DUPLICADO.md.
     */
    ResultadoProcesoCobro procesarCobro(Long idCobro, String usuario, boolean reproceso, boolean omitirControlDuplicado,
            String motivoOmision) throws Throwable;

    /**
     * Seguimiento mensual de cobros personales — una fila por cada {@code CRD.CBCR} cuya fecha
     * de DEPÓSITO ({@code fecha}, no la de registro) cae en el rango, con la huella completa
     * del circuito (registro, aprobación, rechazo, proceso, anulación, reverso) y los tres
     * asientos por su número alterno. Solo lectura: no cambia el circuito. Contrato completo:
     * {@code docs/logica-negocio/crd/API-SEGUIMIENTO-COBROS.md}.
     *
     * TODOS los estados entran, incluidos rechazados y anulados — es una pantalla de
     * seguimiento, filtrar por estado es cosa de la pantalla, no del endpoint.
     *
     * @param desde      : Fecha inicial del rango (inclusive)
     * @param hasta      : Fecha final del rango (inclusive)
     * @return           : Filas ordenadas por fecha de cobro descendente; VACÍA si no hubo
     *                     cobros en el rango (nunca un error: "no hubo cobros" es válido)
     * @throws Throwable : Si desde/hasta vienen nulos o hasta es anterior a desde
     */
    List<FilaSeguimientoCobro> seguimiento(LocalDate desde, LocalDate hasta) throws Throwable;
}
