package com.saa.ejb.crd.service.dto;

import java.util.ArrayList;
import java.util.List;

/** Respuesta de {@code GET /slpr/reglas/{id}}: el resultado de las reglas de otorgamiento y de los documentos obligatorios de una solicitud. No guarda nada. */
public class ReglasSolicitud {

    public Long idSolicitud;
    public static final String AVISO_INFORMATIVO = "Calculo informativo con la formula de las reglas de otorgamiento: no bloquea la solicitud (saa.crd.reglasOtorgamiento esta apagada) y la capacidad puede diferir de la que se aplica hoy.";

    /** {@code true} = {@code saa.crd.reglasOtorgamiento} encendida. Con {@code false} la evaluacion igual viene, marcada como {@link #informativo}. */
    public boolean activa;
    public Long operacion;
    /** {@code true} = {@code saa.crd.reglasOtorgamiento} apagada: la evaluacion y los documentos son solo informativos y NO bloquean nada. */
    public boolean informativo;
    /** {@code true} = estas reglas bloquean el envio y la aprobacion (propiedad encendida). */
    public boolean bloquea;
    /** Texto para mostrar cuando es informativo; {@code null} si bloquea. */
    public String avisoInformativo;
    /** Codigos alternos de TPRQ que el sistema ya evalua: el FE los quita de las casillas de requisitos. */
    public List<String> codigosEvaluados = new ArrayList<String>();
    public String operacionNombre;
    public String condicion;
    public List<ResultadoRegla> reglas = new ArrayList<ResultadoRegla>();
    /** Lo que bloquea (los mensajes de la evaluación: capacidad, cupo y reglas incumplidas). Vacío = pasa. */
    public List<String> mensajes = new ArrayList<String>();
    /** Lo que no bloquea (una regla que no se pudo medir por falta de un dato). */
    public List<String> avisos = new ArrayList<String>();
    /** {@code true} = la capacidad no alcanza y la cuota pasa del tope que admite excepción: ni el Comité la salva. */
    public boolean excedeTopeExcepcion;
    /** Lo que falta de los documentos obligatorios (texto listo para mostrar). */
    public List<String> documentosFaltantes = new ArrayList<String>();
    public List<DocumentoObligatorio> documentos = new ArrayList<DocumentoObligatorio>();

    public static class DocumentoObligatorio {
        public Long idTipoAdjunto;
        public String codigo;
        public String nombre;
        /** Hay un adjunto activo de este tipo en la solicitud. */
        public boolean presente;
        /** Para «SOLICITUD FIRMADA» y «DOCUMENTO DE LA CAUSA»: cubierto por el requisito validado del mismo código (transición, Q16). */
        public boolean cubiertoPorRequisito;
    }
}
