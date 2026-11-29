package com.saa.ejb.cxp.service;

import java.util.List;
import java.util.Map;

import com.saa.basico.util.EntityService;
import com.saa.model.cnt.Asiento;
import com.saa.model.cxc.RetencionV2;
import com.saa.model.cxp.AplicacionPagoCxp;
import com.saa.model.cxp.FacturaCompra;
import com.saa.model.cxp.NotaCreditoCompra;
import com.saa.model.cxp.NotaDebitoCompra;
import com.saa.model.cxp.PagoProgramado;
import com.saa.model.tsr.MovimientoCajaChica;

import jakarta.ejb.Local;

/**
 * Aplicaciones de pago sobre facturas de compra (CXP).
 *
 * Cada abono a una factura de compra se registra como una AplicacionPagoCxp, de
 * modo que el saldo de la factura y los saldos contables reflejen siempre lo
 * mismo.
 *
 * Los métodos aplicar* de retención y notas se invocan DENTRO de la misma
 * transacción en la que se genera el asiento contable del documento: si la
 * aplicación falla, el asiento no debe quedar activo.
 */
@Local
public interface AplicacionPagoCxpService extends EntityService<AplicacionPagoCxp> {

	// ── Aplicaciones automáticas (junto con el asiento del documento) ────────

	/**
	 * Registra el abono a la factura de compra que produce una retención V2
	 * emitida al proveedor.
	 * @param retencion  : Retención V2 emitida
	 * @param asiento    : Asiento contable de la retención
	 * @param idEmpresa  : Id de la empresa contable
	 * @param usuario    : Nombre del usuario que registra
	 * @return           : Aplicación creada
	 * @throws Throwable : Excepcion
	 */
	AplicacionPagoCxp aplicarRetencionEmitida(RetencionV2 retencion, Asiento asiento,
			Long idEmpresa, String usuario) throws Throwable;

	/**
	 * Registra el abono a la factura de compra que produce una nota de crédito
	 * recibida del proveedor.
	 * @param notaCredito : Nota de crédito recibida
	 * @param asiento     : Asiento contable de la nota de crédito
	 * @param idEmpresa   : Id de la empresa contable
	 * @param usuario     : Nombre del usuario que registra
	 * @return            : Aplicación creada
	 * @throws Throwable  : Excepcion
	 */
	AplicacionPagoCxp aplicarNotaCredito(NotaCreditoCompra notaCredito, Asiento asiento,
			Long idEmpresa, String usuario) throws Throwable;

	/**
	 * Igual que {@link #aplicarNotaCredito(NotaCreditoCompra, Asiento, Long, String)}, y además
	 * informa si la nota excede el saldo de su factura (docs/logica-negocio/cxp/NC-EXCEDE-SALDO-FACTURA.md §3):
	 * se aplica solo hasta el saldo de la factura (que nunca queda en negativo), el resto queda como
	 * saldo de la nota de crédito y NO es un error. Si la factura ya está pagada (saldo 0) no se crea
	 * ninguna aplicación y el método devuelve {@code null}.
	 * @param resultado : Mapa donde se pone {@code advertenciaAplicacion} cuando la nota excede el saldo
	 *                    (la clave solo existe en ese caso); puede ser null
	 * @return          : Aplicación creada, o null si no se aplicó nada
	 */
	AplicacionPagoCxp aplicarNotaCredito(NotaCreditoCompra notaCredito, Asiento asiento,
			Long idEmpresa, String usuario, java.util.Map<String, Object> resultado) throws Throwable;

	/**
	 * Registra el INCREMENTO del saldo de la factura de compra que produce una
	 * nota de débito recibida del proveedor. El monto se guarda NEGATIVO.
	 * @param notaDebito : Nota de débito recibida
	 * @param asiento    : Asiento contable de la nota de débito
	 * @param idEmpresa  : Id de la empresa contable
	 * @param usuario    : Nombre del usuario que registra
	 * @return           : Aplicación creada
	 * @throws Throwable : Excepcion
	 */
	AplicacionPagoCxp aplicarNotaDebito(NotaDebitoCompra notaDebito, Asiento asiento,
			Long idEmpresa, String usuario) throws Throwable;

	// ── Aplicaciones desde la pantalla de tesorería ──────────────────────────

	/**
	 * Cruza anticipos del proveedor contra una factura de compra O una liquidación
	 * de compra, indicando solo el monto total: el valor se reparte entre los
	 * anticipos con saldo del mas antiguo al mas nuevo (FIFO) y se genera una
	 * aplicacion por cada uno. Para elegir a mano de que anticipos sale el dinero,
	 * usar {@link #aplicarAnticipos(Long, Long, List, String, Long, Long, String)}.
	 * <p>
	 * <b>Exactamente uno de {@code idFacturaCompra}/{@code idLiquidacionCompra}</b>
	 * debe venir poblado (docs/logica-negocio/cxp/DISENO-CRUCE-ANTICIPO-CONTRA-LIQUIDACION.md
	 * §2.1 y §4.1): ninguno de los dos, o los dos, es {@code IncomeException}. No
	 * se elige uno por el llamador — un cliente que manda los dos está confundido
	 * y hay que decírselo, no adivinar.
	 * @param idFacturaCompra      : Id de la factura de compra, o null si se cruza contra liquidación
	 * @param idLiquidacionCompra  : Id de la liquidación de compra, o null si se cruza contra factura
	 * @param valor                : Valor de anticipo a cruzar
	 * @param fechaAplicacion      : Fecha de la aplicación (formato yyyy-MM-dd, null = hoy)
	 * @param idEmpresa            : Id de la empresa contable
	 * @param idUsuario            : Id del usuario que registra
	 * @param observacion          : Observación de la aplicación
	 * @return                     : Mapa con exito, mensaje, aplicacion, asiento y saldos
	 * @throws Throwable           : Excepcion
	 */
	Map<String, Object> aplicarAnticipo(Long idFacturaCompra, Long idLiquidacionCompra, Double valor,
			String fechaAplicacion, Long idEmpresa, Long idUsuario, String observacion) throws Throwable;

	/**
	 * Cruza anticipos ESPECÍFICOS del proveedor contra una factura de compra O una
	 * liquidación de compra. Ver la nota de exclusividad en
	 * {@link #aplicarAnticipo(Long, Long, Double, String, Long, Long, String)}.
	 * <p>
	 * Cada línea indica de qué anticipo sale el dinero y cuánto, y genera su
	 * propia aplicación con su propio asiento. Es lo que permite deshacer
	 * exactamente los abonos de un anticipo cuando se lo anula, en vez de
	 * estimarlos contra el saldo global del proveedor.
	 * @param idFacturaCompra      : Id de la factura de compra, o null si se cruza contra liquidación
	 * @param idLiquidacionCompra  : Id de la liquidación de compra, o null si se cruza contra factura
	 * @param detalles             : Líneas del cruce: [{idAnticipo, valor}, ...]
	 * @param fechaAplicacion      : Fecha de la aplicación (yyyy-MM-dd, null = hoy)
	 * @param idEmpresa            : Id de la empresa contable
	 * @param idUsuario            : Id del usuario que registra
	 * @param observacion          : Observación de la aplicación
	 * @param permitirOtroProveedor : ÍTEM 1 (docs/logica-negocio/cxp/API-CRUCE-ANTICIPO-OTRO-PROVEEDOR.md
	 *                               §3.2), false por defecto. Con true se salta SOLO la validación de
	 *                               que el anticipo sea del proveedor de la factura — empresa, estado
	 *                               CONFIRMADO y saldo del anticipo se siguen validando igual. El
	 *                               asiento y el PRCC que se mueven pasan a ser los del proveedor
	 *                               DEL ANTICIPO, no los de la factura (§3.3/§3.4).
	 * @return                     : Mapa con exito, mensaje, lineas (una por anticipo),
	 *                               totalCruzado, saldoAnticipos y los saldos del documento
	 * @throws Throwable           : Excepcion si un anticipo no existe, no es del proveedor
	 *                               (salvo permitirOtroProveedor), no está confirmado o no tiene
	 *                               saldo suficiente
	 */
	Map<String, Object> aplicarAnticipos(Long idFacturaCompra, Long idLiquidacionCompra,
			List<Map<String, Object>> detalles, String fechaAplicacion, Long idEmpresa,
			Long idUsuario, String observacion, boolean permitirOtroProveedor) throws Throwable;

	/**
	 * Registra el abono a la factura que produce un pago ya ejecutado por el
	 * banco. Genera el asiento y el movimiento bancario.
	 * Sirve a los dos orígenes: la transferencia que el banco confirma en el
	 * archivo de respuesta, y el débito automático (PGTRDBAT=1), que se aplica
	 * en el mismo momento en que se registra el pago. La diferencia está en la
	 * forma de pago de la aplicación (2=Transferencia / 4=Débito automático) y
	 * en el banco que se guarda; las cuentas del asiento son las mismas.
	 * @param pago       : Pago programado ya ejecutado por el banco
	 * @param idUsuario  : Id del usuario que registra o procesa el pago
	 * @return           : Aplicación creada
	 * @throws Throwable : Excepcion
	 */
	AplicacionPagoCxp aplicarPagoTransferencia(PagoProgramado pago, Long idUsuario) throws Throwable;

	/**
	 * Igual que {@link #aplicarPagoTransferencia(PagoProgramado, Long)}, pero con
	 * control sobre si este pago emite su propio {@code MovimientoBanco} de cheque.
	 * Lo usa {@code PagoProgramadoServiceImpl.aprobar} cuando el cheque respalda
	 * varios pagos (agruparEnUnCheque=true): el movimiento se emite una sola vez
	 * por el total del grupo, no una vez por pago/factura. Sin cheque el parámetro
	 * no tiene efecto.
	 * @param pago                  : Pago programado ya ejecutado por el banco
	 * @param idUsuario             : Id del usuario que registra o procesa el pago
	 * @param emitirMovimientoCheque: false para suprimir el MovimientoBanco individual
	 *                                de este pago cuando tiene cheque (cheque agrupado)
	 * @return                      : Aplicación creada
	 * @throws Throwable            : Excepcion
	 */
	AplicacionPagoCxp aplicarPagoTransferencia(PagoProgramado pago, Long idUsuario,
			boolean emitirMovimientoCheque) throws Throwable;

	/**
	 * Igual que {@link #aplicarPagoTransferencia(PagoProgramado, Long, boolean)}, pero
	 * para un pago que paga una LIQUIDACIÓN de compra ({@code pago.getLiquidacionCompra()})
	 * en vez de una factura. Mismo asiento contable (DEBE CxP proveedor / HABER banco,
	 * {@code AsientoContableService#generarAsientoPagoTransferenciaCxp}) y mismo movimiento
	 * bancario; sólo cambia el documento que recibe la aplicación
	 * ({@link #saldoLiquidacion(Long)}/{@link #recalcularEstadoPagoLiquidacion(Long)} en vez
	 * de {@code saldoFactura}/{@code recalcularEstadoPago}).
	 * @param pago                  : Pago programado ya ejecutado por el banco, con
	 *                                {@code liquidacionCompra} poblado
	 * @param idUsuario             : Id del usuario que registra o procesa el pago
	 * @param emitirMovimientoCheque: false para suprimir el MovimientoBanco individual
	 *                                de este pago cuando tiene cheque (cheque agrupado)
	 * @return                      : Aplicación creada
	 * @throws Throwable            : Excepcion, o IncomeException si el pago no tiene
	 *                                liquidación de compra asociada
	 */
	AplicacionPagoCxp aplicarPagoTransferenciaLiquidacion(PagoProgramado pago, Long idUsuario,
			boolean emitirMovimientoCheque) throws Throwable;

	// ── Aplicación desde caja chica ──────────────────────────────────────────

	/**
	 * Registra el pago (parcial o total) de una factura de compra O una
	 * liquidación de compra con un gasto de caja chica, en vez de reconocer el
	 * gasto contra la cuenta del producto — evita reconocer dos veces un gasto
	 * que ya se reconoció al registrar el documento
	 * (docs/logica-negocio/tsr/PLAN-GASTO-CAJA-CHICA-PAGA-FACTURA.md §2).
	 * <p>
	 * <b>Exactamente uno de {@code idFacturaCompra}/{@code idLiquidacionCompra}</b>
	 * debe venir poblado — ver la nota de exclusividad en
	 * {@link #aplicarAnticipo(Long, Long, Double, String, Long, Long, String)}.
	 * <p>
	 * Revalida en el servidor que el titular del documento sea el beneficiario
	 * del gasto: no alcanza con que el combo del frontend ya haya filtrado.
	 * <p>
	 * El monto aplicado es el valor íntegro del gasto: el diseño es un gasto
	 * por factura (1:1, D2 del documento de diseño), así que no existe un monto
	 * de aplicación distinto — a diferencia del cruce de anticipos, acá no hay
	 * reparto entre varios orígenes.
	 * <p>
	 * No valida lo comprometido en la bandeja de pagos ({@code PagoProgramado}
	 * en estados no confirmados): esa validación es responsabilidad del
	 * llamador, antes de registrar el gasto ({@code PagoProgramadoService
	 * #validaValorContraSaldo}) — acá sólo se valida contra el saldo de
	 * aplicaciones ya activas del documento.
	 * @param idFacturaCompra     : Id de la factura de compra, o null si se paga una liquidación
	 * @param idLiquidacionCompra : Id de la liquidación de compra, o null si se paga una factura
	 * @param movimiento          : Gasto de caja chica ya persistido que paga el documento
	 * @param idPlanCuentaCaja    : Id de la cuenta contable de la caja (CajaChica.planCuenta)
	 * @param idEmpresa           : Id de la empresa contable
	 * @param idUsuario           : Id del usuario que registra
	 * @return                    : Aplicación creada, con su asiento
	 * @throws Throwable          : Excepcion si el documento no existe, no es del mismo
	 *                              proveedor que el gasto, o el monto supera su saldo
	 */
	AplicacionPagoCxp aplicarDesdeCajaChica(Long idFacturaCompra, Long idLiquidacionCompra,
			MovimientoCajaChica movimiento, Long idPlanCuentaCaja, Long idEmpresa, Long idUsuario)
			throws Throwable;

	// ── Reversión ────────────────────────────────────────────────────────────

	/**
	 * Reversa una aplicación: la marca como reversada, anula su asiento,
	 * devuelve el saldo de anticipos si aplica y anula el movimiento bancario.
	 * El estado de pago de la factura se recalcula y graba en el backend.
	 * <p>
	 * ⛔ Rechaza reversar una aplicación de origen caja chica (APLPTDPG =
	 * CAJA_CHICA): el camino válido para esas es anular el gasto
	 * ({@code MovimientoCajaChicaService#anularGasto}), que además valida
	 * cosas que este método no conoce (que el gasto no esté en un cierre, que
	 * no haya un BORRADOR abierto que lo cubra). Ver
	 * docs/logica-negocio/tsr/API-GASTO-CAJA-CHICA.md §3.
	 * @param idAplicacion : Id de la aplicación a reversar
	 * @param motivo       : Motivo de la reversión
	 * @param idUsuario    : Id del usuario que reversa
	 * @return             : Mapa con exito y mensaje
	 * @throws Throwable   : Excepcion, o IncomeException si el origen es caja chica
	 */
	Map<String, Object> revertirAplicacion(Long idAplicacion, String motivo, Long idUsuario)
			throws Throwable;

	/**
	 * Igual que {@link #revertirAplicacion(Long, String, Long)}, con la opción de elegir
	 * cómo tratar el asiento (caso del pago rebotado por el banco, ver
	 * {@code PagoProgramadoService#revertirPagoConfirmado(Long, String, Long, Boolean)}).
	 * Con {@code reversarAsiento=true} genera el asiento de contrapartida y un movimiento
	 * bancario nuevo (crédito) para que la conciliación pueda emparejarlo. {@code false} o
	 * {@code null} es el comportamiento de siempre.
	 * {@code AplicacionPagoCxp} no guarda la cuenta bancaria del pago que la originó (evita
	 * el ciclo APLP → MVCH → PGTR → APLP, ver el javadoc del campo en la entidad), así que
	 * el llamador que sí la tiene ({@code PagoProgramadoServiceImpl}) se la pasa.
	 *
	 * <p>{@code fechaReverso} (2026-09-08, ya disponible en
	 * {@code AsientoService.reversionAsiento(Long, LocalDate)}): fecha real del hecho que
	 * origina el reverso; {@code null} = hoy. Determina {@code fechaAsiento},
	 * {@code numeroMes}/{@code numeroAnio} Y el {@code Periodo} del asiento de reverso, los
	 * tres de la misma fecha. Sólo tiene efecto junto con {@code reversarAsiento=true}.</p>
	 *
	 * <p>⚠️ Si el período de {@code fechaReverso} no existe, o está MAYORIZADO o CERRADO,
	 * {@code AsientoService} lanza {@code IncomeException} tal cual, sin traducir.</p>
	 *
	 * @param idAplicacion    : Id de la aplicación a reversar
	 * @param motivo          : Motivo de la reversión
	 * @param idUsuario       : Id del usuario que reversa
	 * @param reversarAsiento : {@code true} para forzar la reversión con contrapartida
	 * @param fechaReverso    : Fecha real del hecho que origina el reverso; {@code null} = hoy
	 * @param idEmpresa       : Id de la empresa, para el movimiento bancario del reverso
	 * @param cuentaBancaria  : Cuenta bancaria del pago original
	 * @param valor           : Valor del pago original
	 * @return                : Mapa con exito y mensaje
	 * @throws Throwable      : Excepcion, o IncomeException si el origen es caja chica
	 */
	Map<String, Object> revertirAplicacion(Long idAplicacion, String motivo, Long idUsuario,
			Boolean reversarAsiento, java.time.LocalDate fechaReverso, Long idEmpresa,
			com.saa.model.tsr.CuentaBancaria cuentaBancaria, Double valor) throws Throwable;

	/**
	 * Igual que {@link #revertirAplicacion(Long, String, Long)}, pero SIN el
	 * bloqueo de origen caja chica. Es el único camino válido para reversar una
	 * aplicación que vino de un gasto de caja chica, y lo usa exclusivamente
	 * {@code MovimientoCajaChicaServiceImpl#anularGasto} al anular el gasto que
	 * la originó, después de sus propias validaciones (cierre, borrador). No
	 * exponer este método por otro camino (REST, otra pantalla): el bloqueo de
	 * {@link #revertirAplicacion(Long, String, Long)} existe justamente para
	 * forzar a pasar por ahí.
	 * @param idAplicacion : Id de la aplicación a reversar
	 * @param motivo       : Motivo de la reversión
	 * @param idUsuario    : Id del usuario que reversa
	 * @return             : Mapa con exito y mensaje
	 * @throws Throwable   : Excepcion
	 */
	Map<String, Object> revertirAplicacionOrigenCajaChica(Long idAplicacion, String motivo, Long idUsuario)
			throws Throwable;

	/**
	 * Cruza el saldo a favor de una nota de crédito de compra contra OTRA factura del mismo
	 * proveedor (docs/logica-negocio/cxp/NC-EXCEDE-SALDO-FACTURA.md §4). Crea UNA aplicación
	 * {@code NOTA_CREDITO} sin asiento (la nota ya debitó la cuenta por pagar del proveedor al
	 * registrarse: un asiento DEBE X / HABER X solo ensuciaría el mayor) y recalcula el estado de
	 * pago de la factura. Se reversa con {@link #revertirAplicacion(Long, String, Long)}.
	 * <p>
	 * Validaciones, en orden, todas {@code IncomeException}: datos presentes y valor &gt; 0; la nota
	 * existe, es de la empresa, está registrada y vigente y {@code valor <= saldoNC + 0.01}; la
	 * factura existe, es del mismo proveedor y empresa, no está anulada y
	 * {@code valor <= saldoFactura + 0.01}.
	 * @param idNotaCredito   : Id de la nota de crédito de compra
	 * @param idFacturaCompra : Id de la factura contra la que se cruza (exactamente uno de este y idNotaDebito)
	 * @param idNotaDebito    : Id de la nota de débito del proveedor contra la que se cruza: se cruza contra
	 *                          SU factura (la ND no tiene saldo propio) y NO se llena {@code notaDebito} en la
	 *                          fila de APLP, que identifica la aplicación negativa propia de la ND (§4.1)
	 * @param valor           : Valor a cruzar
	 * @param fecha           : Fecha del cruce (yyyy-MM-dd); null = hoy
	 * @param idEmpresa       : Id de la empresa
	 * @param idUsuario       : Id del usuario que cruza
	 * @param observacion     : Observación libre, opcional
	 * @return                : Mapa con exito, mensaje, aplicacion, saldoNotaCredito y saldoFactura
	 * @throws Throwable      : IncomeException si no se cumple alguna validación
	 */
	Map<String, Object> cruzarNotaCredito(Long idNotaCredito, Long idFacturaCompra, Long idNotaDebito, Double valor,
			String fecha, Long idEmpresa, Long idUsuario, String observacion) throws Throwable;

	/**
	 * Aplicaciones ACTIVAS de una nota de crédito de compra (APLPNTCC), la más antigua primero, como
	 * proyección (docs/logica-negocio/cxp/NC-EXCEDE-SALDO-FACTURA.md §4.2): son las aplicaciones a
	 * facturas hechas al registrar la nota y los cruces posteriores de su saldo.
	 * @param idNotaCredito : Id de la nota de crédito de compra
	 * @return              : Mapas con idAplicacion, fechaAplicacion, montoAplicado, idFacturaCompra,
	 *                        numeroFactura, observacion y conAsiento; lista vacía si no tiene
	 * @throws Throwable    : Excepcion
	 */
	List<Map<String, Object>> aplicacionesDeNotaCredito(Long idNotaCredito) throws Throwable;

	/**
	 * Reversa todas las aplicaciones activas originadas por un documento, al
	 * anularlo.
	 * @param tipoDocumento : RETENCION, RETENCION_V2, NOTA_CREDITO o NOTA_DEBITO
	 * @param idDocumento   : Id del documento anulado
	 * @param motivo        : Motivo de la anulación
	 * @param idUsuario     : Id del usuario que anula
	 * @return              : Cantidad de aplicaciones reversadas
	 * @throws Throwable    : Excepcion
	 */
	int revertirAplicacionesDeDocumento(String tipoDocumento, Long idDocumento, String motivo,
			Long idUsuario) throws Throwable;

	/**
	 * Reversa y elimina físicamente las aplicaciones de un documento. Se usa en
	 * el proceso de reversión de la carga de documentos de CXP, que borra los
	 * registros en lugar de anularlos.
	 * @param tipoDocumento : RETENCION, RETENCION_V2, NOTA_CREDITO o NOTA_DEBITO
	 * @param idDocumento   : Id del documento
	 * @return              : Cantidad de aplicaciones eliminadas
	 * @throws Throwable    : Excepcion
	 */
	int eliminarAplicacionesDeDocumento(String tipoDocumento, Long idDocumento, String usuario) throws Throwable;

	// ── Consultas ────────────────────────────────────────────────────────────

	/**
	 * Recupera el historial de aplicaciones de una factura de compra.
	 * @param idFacturaCompra : Id de la factura de compra
	 * @param soloActivas     : true devuelve solo las activas
	 * @return                : Listado de aplicaciones
	 * @throws Throwable      : Excepcion
	 */
	List<AplicacionPagoCxp> consultarPorFactura(Long idFacturaCompra, boolean soloActivas)
			throws Throwable;

	/**
	 * Recupera el historial de aplicaciones de una liquidación de compra.
	 * Equivalente de {@link #consultarPorFactura(Long, boolean)}.
	 * @param idLiquidacionCompra : Id de la liquidación de compra
	 * @param soloActivas         : true devuelve solo las activas
	 * @return                    : Listado de aplicaciones
	 * @throws Throwable          : Excepcion
	 */
	List<AplicacionPagoCxp> consultarPorLiquidacion(Long idLiquidacionCompra, boolean soloActivas)
			throws Throwable;

	/**
	 * Calcula el saldo pendiente de una factura de compra.
	 * @param idFacturaCompra : Id de la factura de compra
	 * @return                : Mapa con total, totalAplicado, saldoPendiente y estadoPago
	 * @throws Throwable      : Excepcion
	 */
	Map<String, Object> saldoFactura(Long idFacturaCompra) throws Throwable;

	/**
	 * Recalcula y graba el estado de pago de una factura de compra a partir de
	 * sus aplicaciones activas.
	 * 1 = Pendiente, 2 = Pagada parcialmente, 3 = Pagada totalmente.
	 * Se invoca automáticamente al crear o reversar una aplicación; también
	 * puede usarse para reprocesar facturas cuyo estado haya quedado desfasado.
	 * @param idFacturaCompra : Id de la factura de compra
	 * @return                : Nuevo estado de pago grabado
	 * @throws Throwable      : Excepcion
	 */
	Long recalcularEstadoPago(Long idFacturaCompra) throws Throwable;

	/**
	 * Calcula el saldo pendiente de una liquidación de compra. Equivalente de
	 * {@link #saldoFactura(Long)} para el documento afectado alternativo.
	 * <p>
	 * ⛔ No confundir con {@code GET /aplp/saldo/{id}} (que resuelve por
	 * {@code FacturaCompra}): {@code FCTC} y {@code LQCC} usan IDENTITY con
	 * numeraciones independientes, así que pasarle un id de liquidación a ese
	 * endpoint devolvería los datos de una factura ajena que coincida en número,
	 * sin ningún error (docs/logica-negocio/cxp/DISENO-CRUCE-ANTICIPO-CONTRA-LIQUIDACION.md §4.2).
	 * @param idLiquidacionCompra : Id de la liquidación de compra
	 * @return                    : Mapa con total, totalAplicado, saldoPendiente y estadoPago
	 * @throws Throwable          : Excepcion
	 */
	Map<String, Object> saldoLiquidacion(Long idLiquidacionCompra) throws Throwable;

	/**
	 * Recalcula y graba el estado de pago de una liquidación de compra a partir
	 * de sus aplicaciones activas. Equivalente de {@link #recalcularEstadoPago(Long)}.
	 * 1 = Pendiente, 2 = Pagada parcialmente, 3 = Pagada totalmente.
	 * @param idLiquidacionCompra : Id de la liquidación de compra
	 * @return                    : Nuevo estado de pago grabado
	 * @throws Throwable          : Excepcion
	 */
	Long recalcularEstadoPagoLiquidacion(Long idLiquidacionCompra) throws Throwable;

	/**
	 * Cartera por pagar completa a una fecha de corte: todos los documentos con saldo
	 * pendiente (facturas, notas de venta y liquidaciones de compra), con antigüedad, resumen
	 * por proveedor y anticipos disponibles — docs/logica-negocio/cxp/API-CARTERA-CXP-CXC.md §3.
	 * Solo resta lo que ya está APLICADO, igual que {@link #saldoFactura(Long)}: una retención o
	 * nota de crédito registrada pero no aplicada no reduce el saldo acá.
	 * @param idEmpresa  : Id de la empresa
	 * @param fechaCorte : Fecha de corte; null = hoy
	 * @param idTitular  : Id del proveedor; null = todos
	 * @return           : Reporte con documentos, resumen por titular, totales y avisos
	 * @throws Throwable : IncomeException si falta la empresa
	 */
	com.saa.ejb.cxp.service.dto.ReporteCartera carteraPorPagar(Long idEmpresa, java.time.LocalDate fechaCorte,
			Long idTitular) throws Throwable;

	/**
	 * Localiza la factura de compra a la que se refiere un documento por su
	 * número. Lanza excepción si no existe o si hay más de una coincidencia.
	 * @param numeroDocumento : Número del documento referenciado
	 * @param idTitular       : Id del proveedor
	 * @param idEmpresa       : Id de la empresa
	 * @return                : Factura de compra encontrada
	 * @throws Throwable      : Excepcion si no hay coincidencia o hay ambigüedad
	 */
	FacturaCompra resolverFacturaCompraPorNumero(String numeroDocumento, Long idTitular,
			Long idEmpresa) throws Throwable;

	/**
	 * ÍTEM 17 (2026-09-15, docs/logica-negocio/tsr/AUDITORIA-ESTADO-CUENTA-TITULAR.md P2): resuelve
	 * el documento sustento de una retención SEGÚN SU TIPO — único punto de decisión, usado tanto
	 * por el PASO 0.1 de {@code RetencionV2ServiceImpl} (valida que exista, antes de firmar) como
	 * por {@code aplicarRetencionEmitida} (el cruce real), para que nunca discrepen.
	 * <ul>
	 * <li>{@code tipoDocReten = "03"} (liquidación de compra) → resuelve en {@code PGS.LQCC}
	 * ({@code LiquidacionCompraCompra}), pasando por la {@code LiquidacionCompra} (CBR.LQCS)
	 * emitida con ese número: si la LQCS existe pero no tiene {@code documentoCxp} generado, lanza
	 * con un mensaje que lo dice explícitamente (no el genérico de "no existe").</li>
	 * <li>Cualquier otro valor ("01"/"02", null, o "04"/"05" — NC/ND como documento sustento, que
	 * este método NO soporta todavía) → {@link #resolverFacturaCompraPorNumero}, igual que hoy.</li>
	 * </ul>
	 * @param tipoDocReten    : {@code DetalleRetencionV2.tipoDocReten} ("01".."05")
	 * @param numeroDocumento : Número del documento referenciado
	 * @param idTitular       : Id del proveedor
	 * @param idEmpresa       : Id de la empresa
	 * @return                : {@code FacturaCompra} o {@code LiquidacionCompraCompra} encontrada,
	 *                          según el tipo
	 * @throws Throwable      : Excepcion si no hay coincidencia, hay ambigüedad, o (para "03") la
	 *                          LQCS no tiene documento CXP generado
	 */
	Object resolverDocumentoSustentoPorTipo(String tipoDocReten, String numeroDocumento,
			Long idTitular, Long idEmpresa) throws Throwable;

	/**
	 * N-8 (c): el sustento tributario SRI (Tabla 5 del ATS) que {@code SustentoTributarioService} le dejo guardado al documento sustento de
	 * una retencion: {@code FCTCCSUS} de la factura de compra o {@code LQCCCSUS} de la liquidacion, el que resuelve
	 * {@link #resolverDocumentoSustentoPorTipo}. Corre en su propia transaccion (REQUIRES_NEW) y ABSORBE todo error devolviendo
	 * {@code null}: el resolutor lanza una excepcion de aplicacion con rollback cuando no encuentra el documento, y esa marca no debe llegar a
	 * la transaccion que genera el XML de la retencion.
	 *
	 * @return el sustento guardado (dos digitos) o {@code null} si el documento no se ubica, es de un tipo que no lo guarda o esta vacio
	 */
	String sustentoDelDocumentoSustento(String tipoDocReten, String numeroDocumento, Long idTitular, Long idEmpresa);
}
