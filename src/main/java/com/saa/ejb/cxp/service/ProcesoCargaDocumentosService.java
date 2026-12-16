package com.saa.ejb.cxp.service;

import java.util.List;
import java.util.Map;
import com.saa.model.cxp.DetalleCargaTxt;
import com.saa.model.cxp.DocumentoCxp;
import com.saa.model.cxp.ProductoPago;
import jakarta.ejb.Local;

/**
 * Servicio principal para el proceso de carga de documentos recibidos del SRI.
 *
 * FLUJO:
 * 1. cargarArchivoTxt()     → Lee el TXT, crea/actualiza DocumentoCxp (único por claveAcceso)
 *                             y registra una DetalleCargaTxt (línea) por cada aparición en el archivo.
 * 2. cargarXmlDocumento()   → Sube el XML del DocumentoCxp. estadoDocumento=2.
 * 3. registrarDocumentoBD() → Parsea el XML y crea registros en tablas destino. estadoDocumento=3.
 * 4. resolverNovedad()      → REEMPLAZAR o MANTENER el documento con novedad.
 * 5. revertirDocumento()    → Elimina registros de tablas destino. estadoDocumento=6.
 */
@Local
public interface ProcesoCargaDocumentosService {

    /**
     * FASE 1: Lee el archivo TXT del SRI.
     * Por cada línea:
     *   - Busca DocumentoCxp por claveAcceso.
     *   - Si NO existe: crea DocumentoCxp (estadoDocumento=1) y línea con resultado=NUEVO.
     *   - Si existe sin diferencias: crea línea con resultado=DUPLICADO (no toca el DocumentoCxp).
     *   - Si existe CON diferencias: actualiza DocumentoCxp (estadoDocumento=5, novedad) y línea resultado=NOVEDAD.
     * Al finalizar, detecta documentos del mismo periodo que estaban activos en cargas anteriores
     * y NO aparecen en esta carga → los marca como NOVEDAD (DESAPARECIDO).
     *
     * @param idPeriodo ID del período contable (CNT.PRDO) al que corresponde esta carga
     * @return Mapa con: idCargaTxt, totalRegistros, nuevos, duplicados, novedades, desaparecidos, detalles
     */
    Map<String, Object> cargarArchivoTxt(String contenidoTxt, String nombreArchivo,
                                          Long idEmpresa, Long idUsuario, Long idPeriodo) throws Throwable;

    /**
     * FASE 2+3 UNIFICADA: Valida el XML, lo guarda en disco y registra en tablas CXP en un solo paso.
     *
     * Los productos que no existan en el sistema se crean automáticamente en el grupo especial
     * "PENDIENTE DE CLASIFICAR". Esto permite completar el registro sin interrupciones.
     * La contabilización posterior bloqueará documentos que tengan productos en ese grupo.
     *
     * Respuesta cuando el XML no coincide con el documento (HTTP 422):
     *   { "valido": false, "errores": ["rucEmisor: esperado=... | en XML=..."], "documento": {...} }
     *
     * Respuesta exitosa (HTTP 200):
     *   { "valido": true, "idDocumentoBD": 234, "tipoTablaDestino": "FACTURA_COMPRA",
     *     "mensaje": "...", "productosPendientes": [...] (vacío si todos clasificados) }
     */
    Map<String, Object> cargarXmlYRegistrar(Long idDocumentoCxp, String contenidoXml,
                                             String pathDestino, Long idEmpresa,
                                             Long idUsuario) throws Throwable;

    /**
     * Igual que {@link #cargarXmlYRegistrar(Long, String, String, Long, Long)}, con la opción de
     * marcar el documento de SEGUROS (docs/logica-negocio/cxp/API-DOCUMENTOS-SEGUROS-CXP.md).
     * La usa {@code DocumentoSeguroCxpService.registrarDesdeXml} (crédito) y el
     * {@code POST /carga-documentos/procesarXml} de siempre.
     *
     * @param esSeguro         true si el documento es de seguros (default false si null)
     * @param idDocumentoSeguro CRD.POSG.POSGCDGO a enlazar; null si todavía no se conoce (lo
     *                          enlaza crédito después con {@code enlazar})
     */
    Map<String, Object> cargarXmlYRegistrar(Long idDocumentoCxp, String contenidoXml,
                                             String pathDestino, Long idEmpresa, Long idUsuario,
                                             Boolean esSeguro, Long idDocumentoSeguro) throws Throwable;

    /**
     * Igual que {@link #cargarXmlYRegistrar(Long, String, String, Long, Long, Boolean, Long)}, con la marca S29
     * {@code sinFactura}: solo válida para una retención recibida (RETENCION_COMPRA_V2) que no afecta a ninguna factura de venta
     * (p. ej. la renta que el banco retiene sobre los intereses de una inversión).
     */
    Map<String, Object> cargarXmlYRegistrar(Long idDocumentoCxp, String contenidoXml,
                                             String pathDestino, Long idEmpresa, Long idUsuario,
                                             Boolean esSeguro, Long idDocumentoSeguro, Boolean sinFactura) throws Throwable;

    /**
     * Verifica si una FacturaCompra tiene productos en el grupo "PENDIENTE DE CLASIFICAR".
     * Debe llamarse antes de generar el asiento contable de una factura de compra.
     *
     * @param idFacturaCompra ID de la FacturaCompra
     * @return Lista de nombres de productos pendientes de clasificar (vacía = puede contabilizar)
     */
    List<String> obtenerProductosPendientesDeClasificar(Long idFacturaCompra) throws Throwable;

    /**
     * Extrae los campos básicos de cabecera de un comprobante XML del SRI, para crear un
     * {@code DocumentoCxp} "desde cero" cuando no vino por la carga del TXT
     * (docs/logica-negocio/cxp/API-DOCUMENTOS-SEGUROS-CXP.md §5.2, usado por
     * {@code DocumentoSeguroCxpService.registrarDesdeXml}). Mismo parseo que usa la carga
     * normal -- no se duplica la lógica de leer el XML, sólo se expone.
     * @param contenidoXml : XML del comprobante (o la respuesta de autorización con el
     *                       comprobante en CDATA, como llega siempre)
     * @return             : Mapa con "claveAcceso", "rucEmisor", "razonSocialEmisor",
     *                       "tipoComprobante" (codDoc), "serieComprobante", "importeTotal";
     *                       cadena vacía para el que no esté en el XML
     * @throws Throwable   : Excepcion si el XML ni siquiera parsea
     */
    Map<String, String> extraerCamposBasicosXml(String contenidoXml) throws Throwable;

    /**
     * FASE 2: Valida y registra el XML de un DocumentoCxp específico. estadoDocumento=2.
     *
     * Valida que el XML corresponda al mismo proveedor y tenga los mismos valores
     * que los registrados en el DocumentoCxp (provenientes del TXT del SRI).
     *
     * Si hay diferencias el documento NO se guarda y se devuelve un mapa con:
     *   - "valido": false
     *   - "errores": List<String> con las diferencias detectadas
     *   - "documento": DocumentoCxp sin modificar
     *
     * Si es correcto devuelve:
     *   - "valido": true
     *   - "documento": DocumentoCxp actualizado con estadoDocumento=2
     *
     * @param idDocumentoCxp ID del DocumentoCxp
     * @return Mapa con resultado de la validación
     */
    /**
     * @param esReembolsoBody flag enviado por el frontend (null = no viene en el body, se autodetecta solo del XML).
     *        Si viene en true, se persiste aunque el XML no tenga reembolsoDetalle.
     *        Si el doc ya tenia esReembolso=1 (marcado antes), NO se pisa a 0.
     */
    Map<String, Object> cargarXmlDocumento(Long idDocumentoCxp, String contenidoXml,
                                            String pathDestino, Long idUsuario,
                                            Boolean esReembolsoBody) throws Throwable;

    /**
     * FASE 3: Parsea el XML y registra en las tablas destino CXP. estadoDocumento=3.
     *
     * @param idDocumentoCxp ID del DocumentoCxp (debe tener estadoDocumento=2)
     * @return Mapa con: idDocumentoBD, tipoTablaDestino, mensaje
     */
    Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp,
                                              Long idEmpresa, Long idUsuario) throws Throwable;

    /**
     * Igual que {@link #registrarDocumentoBD(Long, Long, Long)}, con la opción de marcar la
     * factura como de INTERMEDIARIO (docs/logica-negocio/cxp/DISENO-FACTURA-INTERMEDIARIO.md).
     * A diferencia de "esReembolso" (persistido en {@code DocumentoCxp} al subir el XML), esta
     * marca se decide en el momento de registrar, así que viaja como parámetro acá y no se lee
     * de ningún dato ya guardado. Sólo aplica a facturas registradas una por una desde esta
     * llamada: el registro por lote no la soporta (§7 del diseño, límite conocido).
     *
     * @param idDocumentoCxp           ID del DocumentoCxp (debe tener estadoDocumento=2)
     * @param esIntermediario          true si la factura es de intermediario (default false si null)
     * @param idProductoIntermediario  Producto al que se contabiliza el total; obligatorio si
     *                                 esIntermediario=true, ignorado si es false/null
     * @return Mapa con: idDocumentoBD, tipoTablaDestino, mensaje
     * @throws com.saa.basico.util.IncomeException si esIntermediario=true y falta el producto,
     *         el producto no existe, o no tiene grupo/cuenta contable configurada — nunca cae
     *         a un valor por defecto
     */
    Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp, Long idEmpresa, Long idUsuario,
                                              Boolean esIntermediario, Long idProductoIntermediario)
            throws Throwable;

    /**
     * Igual que {@link #registrarDocumentoBD(Long, Long, Long, Boolean, Long)}, con la opción de
     * marcar el documento de SEGUROS (docs/logica-negocio/cxp/API-DOCUMENTOS-SEGUROS-CXP.md §4).
     * Si {@code esSeguro} viene en false/null pero el {@code DocumentoCxp} ya tiene
     * {@code DCXPESSG=1} (marcado antes por {@code registrarDesdeXml} mientras esperaba
     * clasificación, §5.2), el registro toma esa marca igual — el check del diálogo de
     * Gestión de Documentos llega deshabilitado en ese caso, pero por si acaso no se confía
     * solo en el body.
     *
     * @param esSeguro          true si el documento es de seguros (default false si null)
     * @param idDocumentoSeguro CRD.POSG.POSGCDGO a enlazar si ya se conoce; normalmente null acá
     *                          (se enlaza después con {@code DocumentoSeguroCxpService.enlazar})
     */
    Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp, Long idEmpresa, Long idUsuario,
                                              Boolean esIntermediario, Long idProductoIntermediario,
                                              Boolean esSeguro, Long idDocumentoSeguro)
            throws Throwable;

    /** S29: igual que la anterior, con la marca {@code sinFactura} (retención recibida sin factura de venta; solo RETENCION_COMPRA_V2). */
    Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp, Long idEmpresa, Long idUsuario,
                                              Boolean esIntermediario, Long idProductoIntermediario,
                                              Boolean esSeguro, Long idDocumentoSeguro, Boolean sinFactura)
            throws Throwable;

    /**
     * Igual que {@link #registrarDocumentoBD(Long, Long, Long, Boolean, Long)}, con la observación
     * adicional del usuario (docs/logica-negocio/cxp/PLAN-OBSERVACION-ASIENTO-DOCUMENTOS-CXP.md §2).
     * Es la ÚNICA sobrecarga que escribe {@code DocumentoCxp.observacionAdicional} (PGS.DCXP.DCXPOBAD):
     * las de 3 y 5 parámetros no la tocan, para que un re-registro disparado desde otro camino
     * (completar productos pendientes, novedad, lote) no la borre.
     *
     * @param observacionAdicional texto del usuario, hasta 500 caracteres; se hace {@code trim};
     *                              nulo o sólo espacios se graba como {@code NULL}
     * @throws com.saa.basico.util.IncomeException si, después del trim, supera los 500 caracteres
     *         — no se graba nada
     */
    Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp, Long idEmpresa, Long idUsuario,
                                              Boolean esIntermediario, Long idProductoIntermediario,
                                              String observacionAdicional)
            throws Throwable;

    /**
     * Igual que {@link #registrarDocumentoBD(Long, Long, Long, Boolean, Long, String)}, con la
     * marca de SEGUROS. Es la que usa {@code POST /carga-documentos/registrarBD}: el único
     * llamador que necesita observación adicional y marca de seguros a la vez.
     * @see #registrarDocumentoBD(Long, Long, Long, Boolean, Long, Boolean, Long)
     */
    Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp, Long idEmpresa, Long idUsuario,
                                              Boolean esIntermediario, Long idProductoIntermediario,
                                              String observacionAdicional, Boolean esSeguro,
                                              Long idDocumentoSeguro)
            throws Throwable;

    /** S29: igual que la anterior, con la marca {@code sinFactura} (retención recibida sin factura de venta; solo RETENCION_COMPRA_V2). */
    Map<String, Object> registrarDocumentoBD(Long idDocumentoCxp, Long idEmpresa, Long idUsuario,
                                              Boolean esIntermediario, Long idProductoIntermediario,
                                              String observacionAdicional, Boolean esSeguro,
                                              Long idDocumentoSeguro, Boolean sinFactura)
            throws Throwable;

    /**
     * FASE 4: Resuelve una novedad en un DocumentoCxp.
     * accion={@link com.saa.rubros.AccionNovedad#REEMPLAZAR} (2) → revierte registros previos, carga nuevo XML y re-registra.
     * accion={@link com.saa.rubros.AccionNovedad#MANTENER}   (1) → marca estadoNovedad=3 sin cambios.
     *
     * @param idDocumentoCxp ID del DocumentoCxp (debe tener estadoDocumento=5)
     * @param accion         Rubro 177: 1=MANTENER, 2=REEMPLAZAR
     */
    /**
     * @param esReembolsoBody flag esReembolso del body (null = no viene; si viene marcado se setea en DCXP antes
     *        de re-registrar, usando la regla "nunca pisar a 0 un flag ya en 1").
     */
    Map<String, Object> resolverNovedad(Long idDocumentoCxp, Integer accion,
                                         String contenidoXml, String pathDestino,
                                         Long idUsuario, Boolean esReembolsoBody) throws Throwable;

    /**
     * FASE 5: Revierte un DocumentoCxp, eliminando registros de tablas destino. estadoDocumento=6.
     *
     * @param idDocumentoCxp ID del DocumentoCxp (debe tener estadoDocumento=3)
     */
    Map<String, Object> revertirDocumento(Long idDocumentoCxp, Long idUsuario) throws Throwable;

    /**
     * CASO B, PASO 1 — anula el asiento y deja el documento pendiente de contabilizar.
     *
     * <p>Para cuando la factura está bien pero su contabilidad no (típicamente, la cuenta contable
     * del grupo de producto estaba mal). <b>No borra nada</b>: la factura, sus detalles y sus paths
     * quedan intactos; sólo se anula el asiento y el documento pasa a
     * {@code XML_CARGADO(2)} = «registrado en BD, pendiente de contabilizar».
     *
     * <p>Después de esto se corrigen las cuentas del catálogo y se llama a
     * {@link #recontabilizarDocumento}. Son dos pasos a propósito: el arreglo del catálogo va justo
     * en el medio.
     *
     * <p>Exige que no haya pagos programados vigentes; los ANULADOS y RECHAZADOS no molestan.
     *
     * @throws com.saa.basico.util.IncomeException si el documento no está en REGISTRADO_BD(3) o si
     *         hay pagos vigentes
     */
    Map<String, Object> anularContabilidadDocumento(Long idDocumentoCxp, String motivo,
            Long idUsuario) throws Throwable;

    /**
     * CASO B, PASO 2 — genera el asiento nuevo, ya con las cuentas corregidas.
     *
     * <p>Vuelve a llamar a {@code generarAsientoFacturaCompra} sobre la <b>misma</b> factura y
     * devuelve el documento a {@code REGISTRADO_BD(3)}. Funciona porque
     * {@code DetalleFacturaCompra} no guarda ninguna cuenta contable: el asiento las resuelve del
     * catálogo cada vez que corre.
     *
     * <p>Si falla la generación, el documento <b>queda</b> en {@code XML_CARGADO(2)} para poder
     * corregir y reintentar sin rehacer el paso 1.
     *
     * @throws com.saa.basico.util.IncomeException si el documento no está en XML_CARGADO(2), si no
     *         es una factura de compra, o si el asiento no se puede generar
     */
    Map<String, Object> recontabilizarDocumento(Long idDocumentoCxp, Long idUsuario) throws Throwable;

    /**
     * CASO B, PASO 2 con cambio de marca: pone o quita la marca de intermediario de la factura (FCTCESIN/FCTCPRIN) y
     * la recontabiliza en la misma transacción. No toca pagos, aplicaciones ni idDocumentoSeguro.
     *
     * @param esIntermediario         obligatorio: true marca la factura, false le quita la marca
     * @param idProductoIntermediario producto cuya cuenta de grupo va al DEBE; obligatorio si esIntermediario
     * @param esSeguro                null = no tocar la marca de seguros. true exige intermediario con producto válido y deja
     *                                estadoSeguro como {@code enlazar} (1 sin pagos, 2 con pagos y aviso; si ya estaba marcada,
     *                                no cambia). false la quita, salvo que esté enlazada a una póliza
     * @throws com.saa.basico.util.IncomeException usuario inválido, estado distinto de XML_CARGADO(2), no es factura
     *         de compra, producto sin grupo o cuenta, o el asiento no se puede generar. Nada queda grabado.
     */
    Map<String, Object> recontabilizarComo(Long idDocumentoCxp, Boolean esIntermediario, Long idProductoIntermediario,
            Boolean esSeguro, Long idUsuario) throws Throwable;

    /**
     * CASO A, paso final — marca el documento como {@code ANULADO(7)}.
     *
     * <p><b>Estado terminal: el documento no se puede volver a procesar.</b> Se usa después de
     * anular la factura y su asiento (ver {@code FacturaCompraServiceImpl.anularFacturaCompra}),
     * cuando la anulación es de verdad y no una recontabilización.
     *
     * <p>A diferencia de {@link #revertirDocumento}, <b>no borra nada</b>: los registros siguen
     * existiendo, anulados. Esa es exactamente la diferencia entre {@code ANULADO(7)} y
     * {@code REVERTIDO(6)}.
     *
     * @throws com.saa.basico.util.IncomeException si ya está anulado o si hay pagos vigentes
     */
    Map<String, Object> marcarDocumentoAnulado(Long idDocumentoCxp, String motivo,
            Long idUsuario) throws Throwable;

    /**
     * Anula el documento de la bandeja y, en la misma transacción, el comprobante registrado detrás (factura,
     * liquidación, NC o ND) si está vivo, con el servicio de anulación de su tipo. Acepta un documento que ya está en
     * {@code ANULADO(7)} con el comprobante vivo; si ya está todo anulado, responde {@code sinCambios}.
     *
     * @param anularEnCascada reversar los movimientos relacionados del comprobante; sin él, si los hay, se rechaza
     * @throws com.saa.basico.util.IncomeException movimientos sin reversar o pagos programados vigentes. Nada queda grabado.
     */
    Map<String, Object> marcarDocumentoAnulado(Long idDocumentoCxp, String motivo,
            Long idUsuario, boolean anularEnCascada) throws Throwable;

    /** SOLO LECTURA: los documentos en {@code ANULADO(7)} cuyo comprobante registrado sigue vivo. */
    java.util.List<Map<String, Object>> listarAnuladosConComprobanteVivo() throws Throwable;

    /**
     * Obtiene el resumen de una carga (CargaArchivoTxt) con sus líneas (DetalleCargaTxt).
     */
    Map<String, Object> obtenerResumenCarga(Long idCargaTxt) throws Throwable;

    /**
     * Obtiene un DocumentoCxp por su ID.
     */
    DocumentoCxp obtenerDocumentoPorId(Long id) throws Throwable;

    /**
     * ¿El documento ya tiene su fila destino creada y viva?
     *
     * <p>
     * Es el predicado que ya usaba internamente {@code registrarDocumentoBD} para
     * negarse a registrar dos veces, publicado para que el lote de la fase 3
     * pueda consultarlo <b>antes</b> de llamar. No comprueba que
     * {@code idDocumentoBD} esté poblado sino que la fila siga <b>existiendo</b>:
     * un documento al que se le resolvió una novedad con REEMPLAZAR conserva el
     * id anterior pero sus registros ya se borraron, y ese sí debe volver a
     * registrarse.
     * </p>
     *
     * <p>
     * Con esto el lote distingue los dos casos de "estado 2 con observación": el
     * bloqueado por productos sin clasificar no tiene fila destino y hay que
     * reintentarlo, mientras que la factura de reembolso sin sustentos sí la
     * tiene y lo que necesita es {@code contabilizarReembolso}, no un nuevo
     * registro. Ver §11 decisión 17 del plan de carga automática.
     * </p>
     *
     * @param idDocumentoCxp : Id del DocumentoCxp
     * @return               : true si su tabla destino todavía tiene la fila
     * @throws Throwable     : Excepcion
     */
    boolean tieneRegistroVigente(Long idDocumentoCxp) throws Throwable;

    /**
     * Obtiene un DetalleCargaTxt (línea) por su ID.
     */
    DetalleCargaTxt obtenerDetallePorId(Long id) throws Throwable;

    /**
     * Obtiene todos los DocumentoCxp con novedad pendiente de una empresa.
     */
    List<DocumentoCxp> obtenerNovedadesPendientes(Long idEmpresa) throws Throwable;

    /**
     * FASE 3b: Crea productos faltantes y luego registra el documento en BD.
     * Se llama cuando registrarDocumentoBD devuelve {requiereProductos: true}.
     */
    Map<String, Object> crearProductosYRegistrar(Long idDocumentoCxp, Long idEmpresa, Long idUsuario,
            List<Map<String, Object>> productosConGrupo) throws Throwable;

    // =========================================================
    // Reembolso de gastos (§6.5)
    // =========================================================

    /**
     * Marca o desmarca como reembolso de gastos un documento de la bandeja (DCXP).
     * Si el documento ya esta registrado como FACTURA_COMPRA, cascadea a la factura.
     * Ver reglas completas en CAMBIO-REEMBOLSO-GASTOS-BACKEND.md §6.5.
     */
    Map<String, Object> marcarReembolso(Long idDocumentoCxp, boolean esReembolso, Long idUsuario) throws Throwable;

    /**
     * Contabiliza una factura de reembolso cuya contabilizacion quedo pendiente.
     * Valida las 3 precondiciones del §6.3; si alguna falla lanza IncomeException.
     */
    Map<String, Object> contabilizarReembolso(Long idFacturaCompra, Long idEmpresa, Long idUsuario) throws Throwable;

    /**
     * Recalcula los totales de reembolso de la cabecera desde los RMBF activos.
     * Persiste los 3 totales en FCTC y devuelve cuadratura contra factura.total.
     */
    Map<String, Object> recalcularTotalesReembolso(Long idFacturaCompra) throws Throwable;

    /**
     * Crea un ProductoPago en el grupo POR_CLASIFICAR para el alta manual de sustentos.
     * Si ya existe un producto con ese codigo, lo devuelve sin crear.
     */
    ProductoPago crearProductoPorClasificar(String nombre, String codigo, Long idEmpresa) throws Throwable;

    /**
     * ÍTEM 24 (2026-09-16, docs/logica-negocio/cxp/API-DESCARGA-XML-Y-DESGLOSE-IVA.md §2): resuelve
     * y lee el XML original de un documento CXP -- SÓLO LECTURA, no re-descarga del SRI ni
     * regenera nada.
     * <p>
     * Resolución de la ruta, en orden: {@code DocumentoCxp.pathXml}; si está vacío, la fila más
     * reciente de {@code Path*} del documento destino según {@code tipoTablaDestino}. Ruta
     * relativa se resuelve contra {@code saa.upload.dir} (mismo criterio que
     * {@code FileServiceImpl:36}); ruta absoluta se usa tal cual. Nunca lee fuera de esa raíz.
     * @param idDocumentoCxp : Id del DocumentoCxp
     * @return : {@code null} si el documento no existe (el REST lo traduce a 404 "No existe el
     *           documento..."); si existe, un mapa con {@code encontrado} (boolean) y, cuando es
     *           {@code false}, {@code mensaje} con el motivo exacto del contrato (sin XML, o
     *           archivo no está en el servidor); cuando es {@code true}: {@code nombreArchivo},
     *           {@code contenidoBase64}, {@code mimeType}, {@code tamanoBytes}
     * @throws Throwable : Excepcion
     */
    Map<String, Object> obtenerXmlDocumento(Long idDocumentoCxp) throws Throwable;

    /**
     * Lote #21 - «No aceptada»: el fondo decide no hacerse cargo de las facturas del TXT indicadas. Motivo obligatorio (hasta 500), usuario y fecha. Solo desde estados no registrados
     * (1, 2, 4, 5, 6); nunca desde 3 ni 7. Sin asiento ni registro; guarda el estado anterior para poder revertir. Las que no se pueden marcar vuelven en {@code omitidos} con el motivo.
     * Respuesta: {@code {exito, marcados:[ids], omitidos:[{idDocumentoCxp, motivo}], mensaje}}.
     */
    Map<String, Object> noAceptarDocumentos(List<Long> ids, String motivo, Long idUsuario) throws Throwable;

    /** Lote #21 - revierte la marca «No aceptada»: vuelve al estado anterior guardado y deja quien y cuando revirtio. Solo desde el estado 8. */
    Map<String, Object> revertirNoAceptado(Long idDocumentoCxp, Long idUsuario) throws Throwable;
}
