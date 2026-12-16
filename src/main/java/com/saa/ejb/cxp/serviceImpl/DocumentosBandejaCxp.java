package com.saa.ejb.cxp.serviceImpl;

import java.util.ArrayList;
import java.util.List;

import com.saa.model.cxp.DocumentoCxp;
import com.saa.rubros.EstadoDocumentoCxp;

import jakarta.persistence.EntityManager;

/** Documentos de la bandeja (PGS.DCXP) registrados como una NC, ND o liquidación de compra que se anula. */
final class DocumentosBandejaCxp {

	private DocumentosBandejaCxp() {
	}

	/**
	 * Los deja en ANULADO(7), en la transacción de quien llama. No toca los que ya están en 7 ni los REVERTIDO(6).
	 * @param queSeAnulo : p. ej. «la nota de crédito de compra fue anulada»
	 * @return : ids de los documentos que pasaron a 7
	 */
	static List<Long> anular(EntityManager em, String tipo, Long idComprobante, String queSeAnulo, String motivo) {
		List<Long> anulados = new ArrayList<>();
		List<DocumentoCxp> documentos = em.createQuery(
				"select d from DocumentoCxp d where d.tipoTablaDestino = :tipo and d.idDocumentoBD = :id",
				DocumentoCxp.class)
				.setParameter("tipo", tipo)
				.setParameter("id", idComprobante)
				.getResultList();
		for (DocumentoCxp doc : documentos) {
			Long estado = doc.getEstadoDocumento();
			if (estado != null && (estado == EstadoDocumentoCxp.ANULADO || estado == EstadoDocumentoCxp.REVERTIDO)) {
				continue;
			}
			doc.setEstadoDocumento(EstadoDocumentoCxp.ANULADO);
			doc.setObservacion(com.saa.ejb.rpr.util.TextoBytes.truncarBytes(
					"ANULADO: " + queSeAnulo + ". Motivo: " + motivo, 1990));
			anulados.add(doc.getId());
		}
		return anulados;
	}

	static String texto(List<Long> anulados) {
		if (anulados.isEmpty()) return "";
		if (anulados.size() == 1) return " El documento " + anulados.get(0) + " de la bandeja quedó anulado.";
		return " Los documentos " + anulados + " de la bandeja quedaron anulados.";
	}
}
