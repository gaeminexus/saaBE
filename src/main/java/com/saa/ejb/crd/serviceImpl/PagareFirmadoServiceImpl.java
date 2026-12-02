package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.service.PagareFirmadoService;
import com.saa.ejb.crd.service.ReglaPagareFirmado;
import com.saa.ejb.crd.service.SustitucionPrestamoService;
import com.saa.model.crd.Adjunto;
import com.saa.model.crd.Prestamo;
import com.saa.rubros.Estado;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * Firma del pagare de un prestamo aprobado. El archivo es un adjunto (CRD.ADJN, PRSTCDGO) del tipo PAGARE_FIRMADO que sube Credito con el flujo
 * de adjuntos de siempre; aqui solo se registra la firma y se consulta. No escribe en CRD.EVPR: ese catalogo de eventos lo leen los reportes de
 * cancelados y el reverso en cascada, y un evento ajeno al saldo los ensuciaria.
 */
@Stateless
public class PagareFirmadoServiceImpl implements PagareFirmadoService {

    @PersistenceContext
    private EntityManager em;

    @EJB
    private SustitucionPrestamoService sustitucionPrestamoService;

    @Override
    public Map<String, Object> registrar(Long idPrestamo, String usuario, LocalDate fechaFirma) throws Throwable {
        System.out.println("PagareFirmadoServiceImpl.registrar - prestamo: " + idPrestamo);
        Prestamo p = prestamo(idPrestamo);
        Adjunto adjunto = ultimoAdjunto(idPrestamo);
        String error = ReglaPagareFirmado.errorDeRegistro(p.getIdEstado(), p.getFechaFirmaPagare() != null, adjunto != null, fechaFirma, LocalDate.now(),
            p.getFechaAprobacion() != null ? p.getFechaAprobacion().toLocalDate() : null);
        if (error != null) {
            throw new IncomeException(error);
        }
        if (usuario == null || usuario.trim().isEmpty()) {
            throw new IncomeException("PARAMETRO_INVALIDO: el usuario es obligatorio.");
        }
        p.setFechaFirmaPagare(fechaFirma);
        p.setUsuarioFirmaPagare(recortar(usuario.trim(), 100));
        p.setFechaRegistroFirmaPagare(LocalDateTime.now());
        em.flush();
        return consultar(idPrestamo);
    }

    @Override
    public Map<String, Object> anular(Long idPrestamo, String usuario, String motivo) throws Throwable {
        System.out.println("PagareFirmadoServiceImpl.anular - prestamo: " + idPrestamo);
        Prestamo p = prestamo(idPrestamo);
        String error = ReglaPagareFirmado.errorDeAnulacion(p.getIdEstado(), p.getFechaFirmaPagare() != null, motivo);
        if (error != null) {
            throw new IncomeException(error);
        }
        if (usuario == null || usuario.trim().isEmpty()) {
            throw new IncomeException("PARAMETRO_INVALIDO: el usuario es obligatorio.");
        }
        // La huella de la anulacion queda en la observacion del adjunto (no hay tabla de eventos para esto): quien, cuando y por que.
        Adjunto adjunto = ultimoAdjunto(idPrestamo);
        if (adjunto != null) {
            String previa = adjunto.getObservacion() != null ? adjunto.getObservacion() + " | " : "";
            String nota = previa + "Firma anulada " + LocalDateTime.now().withNano(0) + " por " + usuario.trim() + ": " + motivo.trim();
            adjunto.setObservacion(recortar(nota, 2000));
        }
        p.setFechaFirmaPagare(null);
        p.setUsuarioFirmaPagare(null);
        p.setFechaRegistroFirmaPagare(null);
        em.flush();
        return consultar(idPrestamo);
    }

    @Override
    public Map<String, Object> consultar(Long idPrestamo) throws Throwable {
        Prestamo p = prestamo(idPrestamo);
        Adjunto adjunto = ultimoAdjunto(idPrestamo);
        Map<String, Object> r = new LinkedHashMap<String, Object>();
        r.put("registrado", Boolean.valueOf(p.getFechaFirmaPagare() != null));
        r.put("fechaFirma", p.getFechaFirmaPagare());
        r.put("usuario", p.getUsuarioFirmaPagare());
        r.put("fechaRegistro", p.getFechaRegistroFirmaPagare());
        r.put("idAdjunto", adjunto != null ? adjunto.getCodigo() : null);
        r.put("nombreArchivo", adjunto != null ? adjunto.getNombreArchivo() : null);
        return r;
    }

    @Override
    public String errorParaDesembolso(Long idPrestamo) throws Throwable {
        if (!ReglaPagareFirmado.activa() || idPrestamo == null) {
            return null;
        }
        Prestamo p = em.find(Prestamo.class, idPrestamo);
        if (p == null) {
            return null; // un origen que no es un prestamo no lo decide este candado
        }
        boolean reestructuracion = p.getIdPrestamoOriginal() != null && sustitucionPrestamoService.esReestructuracion(p);
        return ReglaPagareFirmado.errorDeCandado(true, reestructuracion, p.getFechaFirmaPagare() != null, idPrestamo, p.getIdAsoprep());
    }

    private Prestamo prestamo(Long idPrestamo) throws Throwable {
        Prestamo p = idPrestamo != null ? em.find(Prestamo.class, idPrestamo) : null;
        if (p == null) {
            throw new IncomeException("PRESTAMO_NO_ENCONTRADO: no existe el prestamo " + idPrestamo + ".");
        }
        return p;
    }

    /** El adjunto vigente mas reciente del prestamo cuyo tipo es PAGARE_FIRMADO (por codigo alterno). */
    private Adjunto ultimoAdjunto(Long idPrestamo) {
        List<Adjunto> lista = em.createQuery("select a from Adjunto a where a.prestamo.codigo = :p and a.estado = :activo "
            + "and a.tipoAdjunto.codigoAlterno = :tipo order by a.codigo desc", Adjunto.class)
            .setParameter("p", idPrestamo).setParameter("activo", Long.valueOf(Estado.ACTIVO))
            .setParameter("tipo", ReglaPagareFirmado.TIPO_ADJUNTO).setMaxResults(1).getResultList();
        return lista.isEmpty() ? null : lista.get(0);
    }

    private static String recortar(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }
}
