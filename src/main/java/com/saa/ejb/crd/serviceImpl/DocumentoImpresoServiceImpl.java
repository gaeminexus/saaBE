package com.saa.ejb.crd.serviceImpl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.DocumentoImpresoDaoService;
import com.saa.ejb.crd.service.DocumentoImpresoService;
import com.saa.ejb.crd.service.ReglaDocumentoImpreso;
import com.saa.model.crd.DocumentoImpreso;
import com.saa.model.crd.NombreEntidadesCredito;
import com.saa.model.crd.Prestamo;
import com.saa.model.crd.SolicitudPrestamo;
import com.saa.rubros.Estado;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Stateless
public class DocumentoImpresoServiceImpl implements DocumentoImpresoService {

    @EJB
    private DocumentoImpresoDaoService documentoImpresoDaoService;

    @PersistenceContext
    private EntityManager em;

    @Override
    public DocumentoImpreso selectById(Long id) throws Throwable {
        return documentoImpresoDaoService.selectById(id, NombreEntidadesCredito.DOCUMENTO_IMPRESO);
    }

    @Override
    public void remove(List<Long> id) throws Throwable {
        DocumentoImpreso d = new DocumentoImpreso();
        for (Long registro : id) {
            documentoImpresoDaoService.remove(d, registro);
        }
    }

    @Override
    public void save(List<DocumentoImpreso> lista) throws Throwable {
        for (DocumentoImpreso registro : lista) {
            saveSingle(registro);
        }
    }

    @Override
    public List<DocumentoImpreso> selectAll() throws Throwable {
        List<DocumentoImpreso> result = documentoImpresoDaoService.selectAll(NombreEntidadesCredito.DOCUMENTO_IMPRESO);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda total DocumentoImpreso no devolvio ningun registro");
        }
        return result;
    }

    @Override
    public DocumentoImpreso saveSingle(DocumentoImpreso d) throws Throwable {
        System.out.println("saveSingle - DocumentoImpreso");
        String error = ReglaDocumentoImpreso.errorDeFila(d);
        if (error != null) {
            throw new IncomeException(error);
        }
        d.setModulo(d.getModulo().trim().toLowerCase());
        d.setNombreReporte(d.getNombreReporte().trim());
        d.setAplica(d.getAplica().trim().toUpperCase());
        if (d.getExigeFirmado() == null) {
            d.setExigeFirmado(0L);
        }
        if (d.getLlevaUsuario() == null) {
            d.setLlevaUsuario(1L);
        }
        if (d.getCodigo() == null && d.getEstado() == null) {
            d.setEstado(Long.valueOf(Estado.ACTIVO));
        }
        return documentoImpresoDaoService.save(d, d.getCodigo());
    }

    @Override
    public List<DocumentoImpreso> selectByCriteria(List<DatosBusqueda> datos) throws Throwable {
        List<DocumentoImpreso> result = documentoImpresoDaoService.selectByCriteria(datos, NombreEntidadesCredito.DOCUMENTO_IMPRESO);
        if (result.isEmpty()) {
            throw new IncomeException("Busqueda por criterio DocumentoImpreso no devolvio ningun registro");
        }
        return result;
    }

    @Override
    public Map<String, Object> aplicablesDeSolicitud(Long idSolicitud) throws Throwable {
        SolicitudPrestamo s = idSolicitud != null ? em.find(SolicitudPrestamo.class, idSolicitud) : null;
        if (s == null) {
            throw new IncomeException("SOLICITUD_NO_ENCONTRADA: no existe la solicitud " + idSolicitud + ".");
        }
        return armar("SOLICITUD", idSolicitud, s.getMontoSolicitado(), false, s.getIdPrestamo(), idSolicitud);
    }

    @Override
    public Map<String, Object> aplicablesDePrestamo(Long idPrestamo) throws Throwable {
        Prestamo p = idPrestamo != null ? em.find(Prestamo.class, idPrestamo) : null;
        if (p == null) {
            throw new IncomeException("PRESTAMO_NO_ENCONTRADO: no existe el préstamo " + idPrestamo + ".");
        }
        return armar("PRESTAMO", idPrestamo, p.getMontoSolicitado(), true, idPrestamo, null);
    }

    @Override
    public boolean esFirmadoExigidoDeSolicitud(Long idTipoAdjunto) throws Throwable {
        System.out.println("esFirmadoExigidoDeSolicitud - idTipoAdjunto=" + idTipoAdjunto);
        if (idTipoAdjunto == null) {
            return false;
        }
        return ReglaDocumentoImpreso.esFirmadoExigidoDeSolicitud(documentoImpresoDaoService.selectActivos(), idTipoAdjunto);
    }

    @Override
    public String errorAlAprobar(Prestamo prestamo) throws Throwable {
        if (!ReglaDocumentoImpreso.activa() || prestamo == null || prestamo.getCodigo() == null) {
            return null;
        }
        List<String> faltan = new ArrayList<String>();
        Long idSolicitud = solicitudDe(prestamo.getCodigo());
        for (DocumentoImpreso d : documentoImpresoDaoService.selectActivos()) {
            if (ReglaDocumentoImpreso.exigeFirmado(d) && ReglaDocumentoImpreso.alcanzaMonto(d.getMontoDesde(), prestamo.getMontoSolicitado())
                && !tieneFirmado(prestamo.getCodigo(), idSolicitud, d.getIdTipoAdjunto())) {
                faltan.add(d.getEtiqueta());
            }
        }
        return ReglaDocumentoImpreso.errorAlAprobar(faltan, prestamo.getCodigo(), prestamo.getMontoSolicitado());
    }

    private Map<String, Object> armar(String contexto, Long id, Double monto, boolean esPrestamo, Long idPrestamo, Long idSolicitud) throws Throwable {
        // Si la solicitud ya dio un préstamo, su firmado también cuenta (y al revés): se buscan los dos.
        Long prestamoDeLaSolicitud = idPrestamo;
        Long solicitudDelPrestamo = esPrestamo ? solicitudDe(idPrestamo) : idSolicitud;
        List<Map<String, Object>> documentos = new ArrayList<Map<String, Object>>();
        boolean bloquea = false;
        for (DocumentoImpreso d : documentoImpresoDaoService.selectActivos()) {
            if (!ReglaDocumentoImpreso.aplicaEnContexto(d.getAplica(), esPrestamo) || !ReglaDocumentoImpreso.alcanzaMonto(d.getMontoDesde(), monto)) {
                continue;
            }
            boolean exige = ReglaDocumentoImpreso.exigeFirmado(d);
            Map<String, Object> f = new LinkedHashMap<String, Object>();
            f.put("codigo", d.getCodigo());
            f.put("modulo", d.getModulo());
            f.put("nombreReporte", d.getNombreReporte());
            f.put("etiqueta", d.getEtiqueta());
            f.put("orden", d.getOrden());
            f.put("montoDesde", d.getMontoDesde());
            f.put("exigeFirmado", Boolean.valueOf(exige));
            f.put("idTipoAdjunto", d.getIdTipoAdjunto());
            f.put("llevaUsuario", Boolean.valueOf(d.getLlevaUsuario() == null || d.getLlevaUsuario().longValue() == 1L));
            Map<String, Object> parametros = new LinkedHashMap<String, Object>();
            parametros.put(esPrestamo ? "P_PRSTCDGO" : "P_SLPRCDGO", id);
            f.put("parametros", parametros);
            Boolean firmado = null;
            if (exige) {
                firmado = Boolean.valueOf(tieneFirmado(prestamoDeLaSolicitud, solicitudDelPrestamo, d.getIdTipoAdjunto()));
                bloquea = bloquea || !firmado.booleanValue();
            }
            f.put("firmadoCargado", firmado);
            documentos.add(f);
        }
        Map<String, Object> r = new LinkedHashMap<String, Object>();
        r.put("contexto", contexto);
        r.put("id", id);
        r.put("monto", monto);
        r.put("exigenciaActiva", Boolean.valueOf(ReglaDocumentoImpreso.activa()));
        r.put("faltaFirmado", Boolean.valueOf(bloquea));
        r.put("documentos", documentos);
        return r;
    }

    /** La solicitud de la que nació el préstamo, o null. */
    private Long solicitudDe(Long idPrestamo) {
        List<Long> ids = em.createQuery("select s.codigo from SolicitudPrestamo s where s.idPrestamo = :p", Long.class)
            .setParameter("p", idPrestamo).getResultList();
        return ids.isEmpty() ? null : ids.get(0);
    }

    /** ¿Hay un adjunto ACTIVO de ese tipo en el préstamo o en su solicitud? */
    private boolean tieneFirmado(Long idPrestamo, Long idSolicitud, Long idTipoAdjunto) {
        if (idTipoAdjunto == null || (idPrestamo == null && idSolicitud == null)) {
            return false;
        }
        StringBuilder jpql = new StringBuilder("select count(a) from Adjunto a where a.estado = :activo and a.tipoAdjunto.codigo = :tipo and (");
        jpql.append(idPrestamo != null ? "a.prestamo.codigo = :p" : "1 = 0");
        jpql.append(idSolicitud != null ? " or a.idSolicitud = :s" : "").append(")");
        jakarta.persistence.TypedQuery<Long> q = em.createQuery(jpql.toString(), Long.class)
            .setParameter("activo", Long.valueOf(Estado.ACTIVO)).setParameter("tipo", idTipoAdjunto);
        if (idPrestamo != null) {
            q.setParameter("p", idPrestamo);
        }
        if (idSolicitud != null) {
            q.setParameter("s", idSolicitud);
        }
        return q.getSingleResult().longValue() > 0L;
    }
}
