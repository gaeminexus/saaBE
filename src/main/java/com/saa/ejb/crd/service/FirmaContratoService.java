package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.basico.util.EntityService;
import com.saa.ejb.crd.service.dto.ArchivoFirma;
import com.saa.ejb.crd.service.dto.ResultadoOperacionFirma;
import com.saa.ejb.crd.service.dto.TramiteFirma;
import com.saa.model.crd.FirmaContrato;

import jakarta.ejb.Local;

/**
 * Firma electrónica del contrato de adhesión (CRD.FRCN / CRD.FRFR). Diseño:
 * docs/logica-negocio/crd/DISENO-FIRMA-ELECTRONICA-CONTRATO-ADHESION.md. Contrato para el FE:
 * docs/logica-negocio/crd/API-FIRMA-ELECTRONICA-CONTRATO.md.
 *
 * <p>Las operaciones que graban validan el usuario primero (U-2) y corren en una transacción propia. Errores de validación:
 * {@code IncomeException} con un código al inicio del mensaje, antes de tocar nada. Errores del PROVEEDOR: el trámite queda
 * guardado con el error y se devuelve {@link ResultadoOperacionFirma} con {@code exito = false}.</p>
 */
@Local
public interface FirmaContratoService extends EntityService<FirmaContrato> {

    /** Tamaño máximo del PDF firmado cargado a mano: 10 MB. */
    int MAX_BYTES_FIRMADO = 10 * 1024 * 1024;

    /**
     * Crea el trámite y lo manda a firmar. Valida contrato vigente, sin trámite vivo, partícipe con cédula y contacto; genera
     * el PDF (FORMATO_CONTRATO_PENDIENTE mientras no exista el reporte), lo guarda como adjunto con su SHA-256, copia el
     * firmante a CRD.FRFR y llama al proveedor. Si el proveedor falla el trámite queda en PENDIENTE_ENVIO con el error.
     */
    ResultadoOperacionFirma enviarAFirmar(Long idContrato, String usuario, String codigoDactilar) throws Throwable;

    /** Reenvía al proveedor un trámite en PENDIENTE_ENVIO con el mismo PDF (verifica su SHA-256). */
    ResultadoOperacionFirma reintentarEnvio(Long idFirma, String usuario, String codigoDactilar) throws Throwable;

    /**
     * Consulta el estado al proveedor. Si quedó firmado descarga el PDF firmado, lo guarda como adjunto y cierra el trámite.
     * Idempotente: un trámite ya firmado no se vuelve a consultar.
     */
    ResultadoOperacionFirma actualizarEstado(Long idFirma, String usuario) throws Throwable;

    /** Anula un trámite vivo (cancela en el proveedor si ya se envió). Si el proveedor falla, el trámite sigue vivo. */
    ResultadoOperacionFirma anular(Long idFirma, String motivo, String usuario) throws Throwable;

    /** El PDF original o el firmado de un trámite. {@code tipo}: ORIGINAL o FIRMADO. */
    ArchivoFirma descargar(Long idFirma, String tipo) throws Throwable;

    /**
     * El PDF del contrato de adhesión (contrato + Anexo I) para imprimir y firmar a mano. Solo lectura: no llama al proveedor,
     * no crea trámite ni adjunto. CONTRATO_NO_ENCONTRADO si no existe; FORMATO_CONTRATO_PENDIENTE si falta el .jasper.
     */
    byte[] imprimirContrato(Long idContrato) throws Throwable;

    /**
     * Carga a mano el PDF del contrato firmado (mientras Security Data no esté en uso): crea un trámite FIRMADO con proveedor MANUAL, guarda
     * el PDF como el adjunto «firmado» y activa al partícipe (activarPorContratoFirmado). Valida %PDF y tamaño (10 MB). No pisa un trámite vivo ni
     * uno ya firmado. Devuelve el trámite y los avisos.
     */
    ResultadoOperacionFirma cargarFirmadoManual(Long idContrato, String usuario, byte[] pdf) throws Throwable;

    /**
     * Webhook de Security Data (trámite completado). NO confía en el aviso: busca el trámite por processId y, si está ENVIADO, corre el mismo camino de
     * «actualizar» (consulta el estado al proveedor, baja el firmado, lo guarda y activa al partícipe). Usuario de auditoría WEBHOOK-SECURITYDATA.
     * Trámite desconocido, ya firmado o sin acción: procesado=false sin error. Falla del proveedor o de la base: errorInterno=true.
     */
    com.saa.ejb.crd.service.dto.ResultadoWebhookFirma procesarWebhook(String processId) throws Throwable;

    /** Historial de trámites de un contrato (el más reciente primero) con sus firmantes. */
    List<TramiteFirma> consultarPorContrato(Long idContrato) throws Throwable;
}
