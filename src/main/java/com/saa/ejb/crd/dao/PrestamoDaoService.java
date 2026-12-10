package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.Prestamo;

import jakarta.ejb.Local;

@Local
public interface PrestamoDaoService extends EntityDao<Prestamo> {
    
    /**
     * Busca un préstamo por su idAsoprep.
     * @param idAsoprep ID del asociado préstamo
     * @return Préstamo encontrado o null si no existe
     * @throws Throwable Si ocurre algún error
     */
    Prestamo selectByIdAsoprep(Long idAsoprep) throws Throwable;
    
    /**
     * Busca préstamos activos de una entidad para un producto específico.
     * Usado en FASE 2 para encontrar el préstamo correspondiente a un registro del archivo.
     * @param rolPetroComercial Código Petro de la entidad (String)
     * @param codigoPetroProducto Código Petro del producto
     * @return Lista de préstamos activos que coinciden
     * @throws Throwable Si ocurre algún error
     */
    List<Prestamo> selectByEntidadYProductoActivos(String rolPetroComercial, String codigoPetroProducto) throws Throwable;

    /**
     * Busca préstamos activos por IDs numéricos de entidad y producto.
     * Método más eficiente y confiable que evita problemas con espacios en códigos String.
     * @param codigoEntidad ID numérico de la entidad
     * @param codigoProducto ID numérico del producto
     * @return Lista de préstamos activos que coinciden
     * @throws Throwable Si ocurre algún error
     */
    List<Prestamo> selectByEntidadYProductoActivosById(Long codigoEntidad, Long codigoProducto) throws Throwable;

    /**
     * Reproceso de cargas Petro (cuadre Superintendencia C4, decisión D-019): préstamos de la
     * entidad y producto que estaban VIGENTES a la fecha de corte, sin importar su estado de hoy.
     * Entra un préstamo activo hoy (1, 2, 8, 10, 11), o uno terminal hoy (3, 4, 5, 9, 13) que
     * empezó a más tardar en el corte, tiene alguna cuota vencida a más tardar en el corte (si su
     * primera cuota vence después, Petro todavía no la descontaba) y alguna cuota que al corte no estaba saldada
     * (estado distinto de PAGADA/CANCELADA_ANTICIPADA, o saldada sin fecha o con fecha posterior
     * al corte): su cancelación es posterior al mes de la carga. Ordenados por código.
     *
     * @param codigoEntidad  Código de la entidad
     * @param codigoProducto Código del producto
     * @param fechaCorte     Fin del mes de la carga (inclusive)
     * @return Lista de préstamos; vacía si no hay o si falla la consulta
     * @throws Throwable Si ocurre algún error
     */
    List<Prestamo> selectByEntidadYProductoVigentesAlCorte(Long codigoEntidad, Long codigoProducto,
            java.time.LocalDateTime fechaCorte) throws Throwable;

    /**
     * Busca préstamos cuya fecha esté entre el primer y último día del mes indicado.
     */
    List<Prestamo> selectByRangoFechas(java.time.LocalDateTime fechaInicio, java.time.LocalDateTime fechaFin) throws Throwable;

    /** Retorna todos los préstamos con un estadoPrestamo específico */
    List<Prestamo> selectByEstado(Long estado) throws Throwable;

    /**
     * Préstamos cuyo {@code idEstado} (PRSTIDST) está en cualquiera de {@code estados} — mismo
     * criterio que {@link #selectByEstado(Long)}, pero para varios estados en una sola consulta
     * (pólizas de seguro: elegibles con {@code PRSTIDST IN (2, 11)}, nunca dos llamadas y un
     * merge en Java).
     *
     * @param estados estados a incluir (PRSTIDST)
     * @return préstamos en cualquiera de esos estados; vacía si {@code estados} es nulo o vacío
     * @throws Throwable Si ocurre un error
     */
    List<Prestamo> selectByEstados(List<Long> estados) throws Throwable;

    /**
     * Candidatos del seguro de DESGRAVAMEN en UNA consulta agregada (DISENO-PREVIEW-DESGRAVAMEN-RAPIDO.md): préstamos en
     * estado 2 VIGENTE u 11 EN_MORA que tienen al menos una cuota no pagada (4) ni cancelada anticipada (7) con
     * vencimiento posterior a {@code fechaCorte}, con su saldo de capital = Σ por cuota no 4/7 de
     * {@code GREATEST(0, ROUND(DTPRCPTL − Σ PGPRCPPG de pagos no anulados, 2))}. Mismo resultado que cargar las cuotas y
     * los pagos como entidades, sin hidratar nada.
     *
     * Solo cuenta lo concedido hasta el día de corte inclusive: {@code COALESCE(PRSTFCHA, PRSTFCIN) < corte + 1 día} (S17).
     * Con {@code incluirPlazoVencido} el estado 8 (DE_PLAZO_VENCIDO) también es elegible.
     *
     * S19: el saldo ({@code [6]}) es el saldo INSOLUTO a la fecha de corte: {@code DTPRSICP} de la primera cuota no 7 con vencimiento >= primer día del
     * mes de corte (la siguiente si esa no tiene DTPRSICP > 0); si no hay ninguna, el capital impago de las cuotas no 4/7 y {@code [7] = 1}.
     *
     * @return filas {@code [0] PRSTCDGO, [1] PRSTIDAS, [2] PRSTIDST, [3] ENTDRZNS, [4] ENTDNMID, [5] TPPRNMBR, [6] base, [7] 1 si cayó al capital impago}
     */
    List<Object[]> selectCandidatosDesgravamen(java.time.LocalDate fechaCorte, boolean incluirPlazoVencido) throws Throwable;

    /**
     * Préstamos que sustituyen a {@code idOriginal} (PRSTPROR) y siguen EN TRÁMITE: estado 1 GENERADO, 6 PENDIENTE o 14
     * APROBADO. {@code idExcluido} (el préstamo que se edita o aprueba) no cuenta; puede ser {@code null}.
     */
    List<Prestamo> selectSustitutosEnCurso(Long idOriginal, Long idExcluido) throws Throwable;

    /**
     * Sección «Solicitudes» del dashboard en UNA consulta agregada (sin hidratar entidades). {@code desde} inclusive y
     * {@code hastaExclusivo} exclusivo (instantes); {@code idFilial} (ENTD.FLLLCDGO) e {@code idProducto} opcionales.
     *
     * @return 12 números, en pares {@code (cantidad, monto)}: recibidas, en trámite (1 y 6), aprobadas (14),
     *         desembolsadas, rechazadas (7), anuladas (12)
     */
    Object[] selectResumenSolicitudes(java.time.LocalDateTime desde, java.time.LocalDateTime hastaExclusivo,
            Long idFilial, Long idProducto) throws Throwable;

    /** Referencia al préstamo por su código, sin consultar (para asociarlo a otra entidad). */
    Prestamo referencia(Long codigo);

    /**
     * Préstamos VIGENTES de una entidad: todos los que NO están en uno de los tres estados
     * terminales — 3 CANCELADO, 4 CANCELADO_ANTICIPADO, 5 CANCELADO_POR_NOVACION.
     *
     * <p>Filtra por <b>{@code PRSTIDST}</b> ({@code idEstado}), que es el estado operativo del
     * préstamo. <b>Nunca por {@code ESPSCDGO}</b> ({@code estadoPrestamo}): esa columna es la FK
     * al catálogo {@code CRD.ESPS} y filtrar por ella devuelve resultados vacíos o
     * silenciosamente incorrectos.</p>
     *
     * <p>Los préstamos con {@code idEstado} nulo SÍ entran: un estado sin poblar no es un estado
     * terminal, y este método alimenta un aviso informativo donde subreportar deuda es peor que
     * sobrereportarla.</p>
     *
     * <p>Usado por {@code GET /rest/dvap/deudaVigente/{idEntidad}} para avisar al operador de la
     * deuda del partícipe antes de devolverle sus aportes. Es un AVISO: no bloquea nada.</p>
     *
     * @param codigoEntidad ID numérico de la entidad (partícipe)
     * @return Listado de préstamos no terminales de la entidad; lista VACÍA si no tiene ninguno
     *         o si falla la consulta (el aviso nunca debe romper la pantalla)
     * @throws Throwable Si ocurre algún error
     */
    List<Prestamo> selectVigentesByEntidad(Long codigoEntidad) throws Throwable;

    /**
     * Cuenta los préstamos de una entidad que estén en estado vigente (2), de plazo vencido (8) o en mora (11).
     * Usado en la generación del G45 para determinar si una entidad tiene más de un préstamo activo.
     * Corregido 2026-09-30 (API-PASE-A-PLAZO-VENCIDO.md §5): el javadoc tenía los códigos al
     * revés — manda {@code com.saa.rubros.EstadoPrestamo}.
     * @param codigoEntidad ID numérico de la entidad
     * @return cantidad de préstamos en esos estados para la entidad
     */
    long countVigentesMoraVencidosByEntidad(Long codigoEntidad) throws Throwable;

    /**
     * Verifica si una entidad tiene algún préstamo cancelado (3) o cancelado anticipado (4)
     * cuya última cuota (MAX numeroCuota) tenga fechaVencimiento >= fechaInicio del período de ejecución.
     * Usado en G45 para excluir entidades con préstamos cancelados en o después del inicio del período.
     * @param codigoEntidad ID numérico de la entidad
     * @param fechaInicio   Primer día del mes de ejecución
     * @return cantidad de préstamos cancelados/cancelados anticipados con última cuota >= fechaInicio
     */
    long countPrestamosConUltimaCuotaEnPeriodoByEntidad(Long codigoEntidad, java.time.LocalDateTime fechaInicio, java.time.LocalDateTime fechaFin) throws Throwable;

    /**
     * TODOS los préstamos de una entidad, en cualquier estado (a diferencia de
     * {@link #selectVigentesByEntidad}), ordenados por código. Mismo criterio que ya usaba
     * el frontend por {@code selectByCriteria} (entidad.codigo = idEntidad, orderBy codigo)
     * para la pestaña de préstamos de participe-dash — pedido 1 del plan de devengo de
     * aportes: reemplaza ese {@code selectByCriteria} compartido por 12 pantallas, que
     * lanzaba excepción con lista vacía.
     *
     * @param codigoEntidad ID numérico de la entidad (partícipe)
     * @return Préstamos de la entidad; lista VACÍA si no tiene ninguno (no es un error)
     * @throws Throwable Si ocurre algún error
     */
    List<Prestamo> selectByEntidad(Long codigoEntidad) throws Throwable;

    /**
     * De una lista de códigos, cuáles existen realmente en {@code CRD.PRST}, con su
     * {@code idEstado} (PRSTIDST). Reemplaza un {@code selectById} por código para saber si un
     * préstamo existe sin traer la entidad completa ni lanzar {@code NoResultException} por
     * cada código ausente. El estado del préstamo lo necesita {@code capitalPagado}: un
     * préstamo {@code CANCELADO_ANTICIPADO} (4) da por pagado TODO su capital sin mirar el
     * estado de cada cuota — decisión del usuario, 2026-09-10
     * (docs/logica-negocio/crd/API-SALDOS-PRESTAMO.md §3bis).
     *
     * <p>Único llamador: {@code PrestamoServiceImpl.calcularSaldosEnLote}. No hay otro
     * consumidor de "sólo códigos existentes" en el repo; por eso este método reemplaza al
     * antiguo {@code selectCodigosExistentes} en vez de agregarse al lado.</p>
     *
     * <p>Fragmenta internamente en bloques de 900 para no chocar con el límite de Oracle de
     * 1000 elementos en {@code IN (...)} (ORA-01795).</p>
     *
     * @param codigos Códigos a verificar
     * @return Filas {@code Object[]{Long idPrestamo, Long idEstado}} de los códigos que
     *         existen, en cualquier orden; lista vacía si {@code codigos} es nulo o vacío
     * @throws Throwable Si ocurre algún error
     */
    List<Object[]> selectCodigosYEstadoExistentes(List<Long> codigos) throws Throwable;

    /**
     * Mayor {@code idAsoprep} (PRSTIDAS) de TODO {@code CRD.PRST}, sin filtrar por estado
     * (U6.1 de PLAN-CICLO-OTORGAMIENTO.md: {@code aprobar} asigna MAX + 1).
     *
     * <p>A diferencia de otras búsquedas de este DAO, <b>NO absorbe errores</b>: si la consulta
     * falla, lanza. Devolver {@code null} por un error haría arrancar la numeración en 1 y
     * duplicaría números.</p>
     *
     * @return el mayor idAsoprep, o {@code null} si ningún préstamo tiene uno
     * @throws Throwable Si ocurre algún error
     */
    Long selectMaxIdAsoprep() throws Throwable;

    /**
     * Préstamos de un socio en el estado dado (PRSTIDST) que ya tienen orden de desembolso (PRSTIDPG no nulo).
     * Sirve para sincronizar la cuenta de destino de las órdenes pendientes.
     */
    List<Prestamo> selectByEntidadEstadoConOrdenPago(Long idEntidad, Long idEstado) throws Throwable;

    /** Préstamos con su entidad y su producto, en lote (sin una consulta por préstamo). */
    List<Prestamo> selectConEntidadYProducto(List<Long> idsPrestamo) throws Throwable;

    /**
     * S19: la fecha de vencimiento de la cuota que dio la base de desgravamen de cada préstamo (primera cuota no 7 con vencimiento >= primer día del mes de
     * corte y DTPRSICP > 0). Un préstamo sin esa cuota no aparece (usó el capital impago).
     *
     * @return filas {@code [0] PRSTCDGO, [1] DTPRFCVN}
     */
    List<Object[]> selectVencimientoCuotaBase(List<Long> idsPrestamo, java.time.LocalDate fechaCorte) throws Throwable;

    /**
     * S20: los préstamos hoy CERRADOS (3, 4, 5, 13) que a la fecha de corte eran asegurables: concedidos hasta el corte (S17) y con al menos una cuota
     * no 7 con vencimiento &gt;= primer día del mes de corte y DTPRSICP &gt; 0 (el mismo criterio de la base S19).
     *
     * @return filas {@code [0] PRSTCDGO, [1] saldo insoluto al corte (S19: DTPRSICP de esa primera cuota)}
     */
    /**
     * S24: el vencimiento de la última cuota no CANCELADA ANTICIPADA (7) de cada préstamo, en lote.
     *
     * @return filas {@code [0] PRSTCDGO, [1] MAX(DTPRFCVN)}; un préstamo sin cuotas no aparece
     */
    List<Object[]> selectUltimaCuotaVigente(List<Long> idsPrestamo) throws Throwable;

    List<Object[]> selectTerminalesAsegurablesAlCorte(java.time.LocalDate fechaCorte) throws Throwable;
}
