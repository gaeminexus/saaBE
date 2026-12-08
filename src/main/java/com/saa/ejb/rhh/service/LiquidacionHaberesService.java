package com.saa.ejb.rhh.service;

import java.time.LocalDate;
import java.util.Map;

import com.saa.model.rhh.Liquidacion;
import com.saa.model.rhh.ResultadoLiquidacion;

import jakarta.ejb.Local;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * @author GaemiSoft
 * <p>Liquidacion de haberes: el finiquito del colaborador que sale.</p>
 *
 * <h3>Todo sale de la parametria</h3>
 *
 * <p>Ningun porcentaje, tope ni plazo esta en el codigo. El desahucio sale de
 * <code>PRNMDSPR</code>, la indemnizacion de <code>PRNMDIMN</code>, <code>PRNMDIMX</code> y
 * <code>PRNMDIAN</code>, y que cada rubro corresponda o no lo decide la <b>causal</b>
 * (<code>RHH.CSTR</code>), no una lista en Java.</p>
 *
 * <h3>Los decimos y las vacaciones no se recalculan aqui</h3>
 *
 * <p>Se piden a <code>BeneficioSocialService</code> y a
 * <code>AcreditacionVacacionesService</code>, que ya los saben calcular y estan congelados.
 * Reimplementarlos habria creado una segunda verdad para el mismo numero.</p>
 *
 * <h3>Un neto negativo se registra</h3>
 *
 * <p>A diferencia del rol, aqui el neto negativo <b>no lanza</b>: significa que el trabajador
 * debe dinero a la empresa —anticipos, prestamos internos— y ese saldo hay que registrarlo para
 * gestionarlo, no hacerlo desaparecer.</p>
 */
@Local
public interface LiquidacionHaberesService {

    /**
     * Calcula el finiquito <b>sin persistir nada</b>, para que el usuario lo revise.
     *
     * @param idContrato	: Id del contrato que termina
     * @param fechaSalida	: Fecha de salida
     * @param idCausal		: Causal de terminacion
     * @return				: El finiquito con sus rubros
     * @throws Throwable	: Excepcion
     */
    @TransactionAttribute(TransactionAttributeType.SUPPORTS)
    ResultadoLiquidacion simular(Long idContrato, LocalDate fechaSalida, Long idCausal) throws Throwable;

    /**
     * Calcula el finiquito y lo persiste con sus rubros en <code>TMLQ</code>.
     *
     * <p>Idempotente mientras la liquidacion no este aprobada: recalcular rehace los rubros.</p>
     *
     * @param idContrato	: Id del contrato que termina
     * @param fechaSalida	: Fecha de salida
     * @param idCausal		: Causal de terminacion
     * @param observaciones	: Observaciones
     * @param usuario		: Usuario que ejecuta
     * @return				: La liquidacion persistida
     * @throws Throwable	: Excepcion
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    Liquidacion calcular(Long idContrato, LocalDate fechaSalida, Long idCausal,
            String observaciones, String usuario) throws Throwable;

    /**
     * Aprueba la liquidacion. Desde aqui ya no se recalcula.
     *
     * @param idLiquidacion	: Id de la liquidacion
     * @param usuario		: Usuario que aprueba
     * @throws Throwable	: Excepcion
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    void aprobar(Long idLiquidacion, String usuario) throws Throwable;

    /**
     * Ejecuta la salida: cierra el contrato, cesa al empleado, genera el aviso de salida al
     * IESS, cancela los descuentos recurrentes vigentes y caduca los saldos de vacaciones.
     *
     * <p>Es el punto de no retorno del ciclo del colaborador, y por eso exige la liquidacion
     * <b>aprobada</b>: ejecutar la salida sobre un finiquito que todavia se puede recalcular
     * dejaria al empleado cesante con un finiquito que cambia.</p>
     *
     * @param idLiquidacion	: Id de la liquidacion
     * @param usuario		: Usuario que ejecuta
     * @throws Throwable	: Excepcion
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    void ejecutarSalida(Long idLiquidacion, String usuario) throws Throwable;

    /**
     * Anula un finiquito que no se ha pagado ni ha ejecutado su salida: anula su asiento, devuelve a
     * RETENIDO los valores no pagados que absorbio y lo deja en ANULADA.
     *
     * @param idLiquidacion	: Id de la liquidacion
     * @param usuario		: Usuario que anula
     * @param motivo		: Motivo, al menos 10 caracteres sin contar espacios
     * @return				: La liquidacion anulada
     * @throws Throwable	: Excepcion
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    Liquidacion anular(Long idLiquidacion, String usuario, String motivo) throws Throwable;

    /**
     * Registra el pago del finiquito en la bandeja de Tesoreria. Idempotente.
     *
     * @param idLiquidacion	: Id de la liquidacion
     * @param usuario		: Usuario que pide el pago
     * @param idUsuario		: Id del mismo usuario (SCP.PJRQ), lo exige el circuito de pagos
     * @return				: Mapa con "liquidacion" e "idPago"
     * @throws Throwable	: Excepcion
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    Map<String, Object> pagar(Long idLiquidacion, String usuario, Long idUsuario) throws Throwable;

    /**
     * Trae el estado del pago de Tesoreria: CONFIRMADO pasa a PAGADA; RECHAZADO o ANULADO sueltan el pago.
     *
     * @param idLiquidacion	: Id de la liquidacion
     * @param usuario		: Usuario que pide la sincronizacion
     * @return				: La liquidacion
     * @throws Throwable	: Excepcion
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    Liquidacion sincronizarPago(Long idLiquidacion, String usuario) throws Throwable;

    /**
     * Igual que {@link #sincronizarPago}, para getAll/getId, que no reciben usuario. No genera asientos.
     *
     * @param idLiquidacion	: Id de la liquidacion
     * @return				: La liquidacion, con estadoPago lleno si tiene pago
     * @throws Throwable	: Excepcion
     */
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    Liquidacion sincronizarPagoAlConsultar(Long idLiquidacion) throws Throwable;

    /** Conceptos de la empresa que se pueden agregar como rubro manual del finiquito. */
    @TransactionAttribute(TransactionAttributeType.SUPPORTS)
    java.util.List<com.saa.model.rhh.ConceptoNomina> conceptosManuales(Long idEmpresa) throws Throwable;

    /** Agrega un rubro manual a un finiquito CALCULADO. Devuelve "liquidacion" y "rubros". */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    Map<String, Object> agregarRubro(Long idLiquidacion, Long idConcepto, String descripcion, Double valor,
            String motivo, String usuario) throws Throwable;

    /** Ajusta el valor de un rubro, con motivo; guarda el valor calculado. Devuelve "liquidacion" y "rubros". */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    Map<String, Object> ajustarRubro(Long idLiquidacion, Long idDetalle, Double valor, String motivo,
            String usuario) throws Throwable;

    /** Quita un rubro manual. Devuelve "liquidacion" y "rubros". */
    @TransactionAttribute(TransactionAttributeType.REQUIRED)
    Map<String, Object> quitarRubro(Long idLiquidacion, Long idDetalle, String usuario) throws Throwable;

}
