package com.saa.ejb.cxp.serviceImpl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.cnt.util.CentroCostoException;
import com.saa.ejb.cxp.service.CentroCostoTributarioService;
import com.saa.ejb.cxp.service.SustentoCentroCosto;
import com.saa.model.cnt.CentroCosto;
import com.saa.model.cnt.CentroCostoIva;
import com.saa.model.cnt.CentroCostoSustento;
import com.saa.model.cnt.PlanCuenta;
import com.saa.rubros.Rubros;
import com.saa.rubros.SustentoTributarioSri;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Stateless
public class CentroCostoTributarioServiceImpl implements CentroCostoTributarioService {

    @PersistenceContext
    private EntityManager em;

    @Override
    public Set<String> sustentosPermitidos(Long idCentroCosto) {
        Set<String> r = new LinkedHashSet<String>();
        if (idCentroCosto == null) {
            return r;
        }
        List<String> filas = em.createQuery(
                "select e.codigoSustento from CentroCostoSustento e where e.idCentroCosto = :c and e.estado = 1 order by e.codigoSustento",
                String.class).setParameter("c", idCentroCosto).getResultList();
        r.addAll(filas);
        return r;
    }

    @Override
    public void validarEleccion(Long idCentroCosto, String codigoSustento) throws Throwable {
        if (!SustentoCentroCosto.sustentoActivo()) {
            return;
        }
        Set<String> permitidos = sustentosPermitidos(idCentroCosto);
        String error = SustentoCentroCosto.errorDeEleccion(idCentroCosto, permitidos, codigoSustento);
        if (error == null && permitidos.isEmpty() && codigoSustento != null && !codigoSustento.trim().isEmpty()
                && !esVigente(codigoSustento.trim())) {
            error = "El sustento " + codigoSustento.trim() + " no es un codigo vigente del catalogo SRI (Tabla 5).";
        }
        if (error != null) {
            throw new CentroCostoException(CentroCostoException.SUSTENTO + ": " + error);
        }
    }

    private boolean esVigente(String codigo) {
        Number n = (Number) em.createNativeQuery(
                "select count(*) from PGS.TSRI t join PGS.LSRI l on t.lsri = l.id where l.tabla = ?1 and t.codigo = ?2 and t.estado = 1")
                .setParameter(1, SustentoTributarioSri.LSRI_TABLA).setParameter(2, codigo).getSingleResult();
        return n.longValue() > 0;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> sustentosParaCentro(Long idCentroCosto, boolean conIva) throws Throwable {
        Set<String> permitidos = sustentosPermitidos(idCentroCosto);
        List<Object[]> catalogo = em.createNativeQuery(
                "select t.codigo, t.detalle from PGS.TSRI t join PGS.LSRI l on t.lsri = l.id where l.tabla = ?1 and t.estado = 1 order by t.codigo")
                .setParameter(1, SustentoTributarioSri.LSRI_TABLA).getResultList();
        List<Map<String, Object>> lista = new ArrayList<Map<String, Object>>();
        for (Object[] f : catalogo) {
            String cod = f[0] != null ? f[0].toString() : null;
            if (cod == null || (!permitidos.isEmpty() && !permitidos.contains(cod))) {
                continue;
            }
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            m.put("codigo", cod);
            m.put("nombre", f[1] != null ? f[1].toString() : null);
            lista.add(m);
        }
        // Automatico: solo el de la regla base (IVA + centro con credito); la excepcion por grupo de producto necesita las lineas del documento.
        String automatico = !conIva ? SustentoTributarioSri.COSTO_GASTO_IR : automaticoConIva(idCentroCosto);
        Map<String, Object> r = new LinkedHashMap<String, Object>();
        r.put("idCentroCosto", idCentroCosto);
        r.put("activa", SustentoCentroCosto.sustentoActivo());
        r.put("restringe", !permitidos.isEmpty());
        r.put("sustentos", lista);
        r.put("automatico", automatico);
        r.put("sugerido", SustentoCentroCosto.sugerido(permitidos, automatico));
        return r;
    }

    @SuppressWarnings("unchecked")
    private String automaticoConIva(Long idCentroCosto) {
        Number rubros = (Number) em.createNativeQuery("select count(*) from SCP.PRBR r where r.PRBRALTR = ?1")
                .setParameter(1, Rubros.CXP_CENTROS_COSTO_CREDITO_TRIBUTARIO).getSingleResult();
        if (rubros.longValue() == 0 || idCentroCosto == null) {
            return SustentoTributarioSri.CREDITO_TRIBUTARIO_IVA;
        }
        List<Object> filas = em.createNativeQuery(
                "select d.PDTRVLRN from SCP.PDTR d join SCP.PRBR r on r.PRBRCDGO = d.PRBRCDGO where r.PRBRALTR = ?1 and d.PDTRESTD = 1 and d.PDTRVLRN = ?2")
                .setParameter(1, Rubros.CXP_CENTROS_COSTO_CREDITO_TRIBUTARIO).setParameter(2, idCentroCosto).getResultList();
        return filas.isEmpty() ? SustentoTributarioSri.COSTO_GASTO_IR : SustentoTributarioSri.CREDITO_TRIBUTARIO_IVA;
    }

    @Override
    public PlanCuenta cuentaIva(Long idCentroCosto, String codigoIvaSri) {
        if (!SustentoCentroCosto.usaCuentaDelCentro(idCentroCosto) || codigoIvaSri == null) {
            return null;
        }
        List<Long> ids = em.createQuery(
                "select c.idPlanCuenta from CentroCostoIva c where c.idCentroCosto = :cc and c.codigoIva = :iva and c.estado = 1 and c.idPlanCuenta is not null",
                Long.class).setParameter("cc", idCentroCosto).setParameter("iva", codigoIvaSri.trim()).setMaxResults(1).getResultList();
        return ids.isEmpty() ? null : em.find(PlanCuenta.class, ids.get(0));
    }

    @Override
    public List<CentroCostoSustento> sustentosDelCentro(Long idCentroCosto) {
        return em.createQuery("select e from CentroCostoSustento e where e.idCentroCosto = :c order by e.codigoSustento", CentroCostoSustento.class)
                .setParameter("c", idCentroCosto).getResultList();
    }

    @Override
    public CentroCostoSustento guardarSustento(CentroCostoSustento fila) throws Throwable {
        if (fila == null || fila.getIdCentroCosto() == null || fila.getCodigoSustento() == null || fila.getCodigoSustento().trim().isEmpty()) {
            throw new IncomeException("Indique el centro de costo y el codigo de sustento.");
        }
        fila.setCodigoSustento(fila.getCodigoSustento().trim());
        if (em.find(CentroCosto.class, fila.getIdCentroCosto()) == null) {
            throw new IncomeException("No existe el centro de costo " + fila.getIdCentroCosto() + ".");
        }
        if (!esVigente(fila.getCodigoSustento())) {
            throw new IncomeException("El sustento " + fila.getCodigoSustento() + " no es un codigo vigente del catalogo SRI (Tabla 5).");
        }
        if (fila.getEstado() == null) {
            fila.setEstado(1L);
        }
        List<CentroCostoSustento> otras = em.createQuery(
                "select e from CentroCostoSustento e where e.idCentroCosto = :c and e.codigoSustento = :s", CentroCostoSustento.class)
                .setParameter("c", fila.getIdCentroCosto()).setParameter("s", fila.getCodigoSustento()).getResultList();
        for (CentroCostoSustento o : otras) {
            if (fila.getCodigo() == null || !fila.getCodigo().equals(o.getCodigo())) {
                throw new IncomeException("El centro ya tiene configurado el sustento " + fila.getCodigoSustento() + ".");
            }
        }
        if (fila.getCodigo() == null) {
            em.persist(fila);
            return fila;
        }
        return em.merge(fila);
    }

    @Override
    public void eliminarSustento(Long id) throws Throwable {
        CentroCostoSustento f = id != null ? em.find(CentroCostoSustento.class, id) : null;
        if (f != null) {
            em.remove(f);
        }
    }

    @Override
    public List<CentroCostoIva> ivaDelCentro(Long idCentroCosto) {
        return em.createQuery("select e from CentroCostoIva e where e.idCentroCosto = :c order by e.codigoIva", CentroCostoIva.class)
                .setParameter("c", idCentroCosto).getResultList();
    }

    @Override
    public CentroCostoIva guardarIva(CentroCostoIva fila) throws Throwable {
        if (fila == null || fila.getIdCentroCosto() == null || fila.getCodigoIva() == null || fila.getCodigoIva().trim().isEmpty()
                || fila.getIdPlanCuenta() == null) {
            throw new IncomeException("Indique el centro de costo, el codigo de tarifa del IVA y la cuenta.");
        }
        fila.setCodigoIva(fila.getCodigoIva().trim());
        if (em.find(CentroCosto.class, fila.getIdCentroCosto()) == null) {
            throw new IncomeException("No existe el centro de costo " + fila.getIdCentroCosto() + ".");
        }
        if (em.find(PlanCuenta.class, fila.getIdPlanCuenta()) == null) {
            throw new IncomeException("No existe la cuenta " + fila.getIdPlanCuenta() + ".");
        }
        if (fila.getEstado() == null) {
            fila.setEstado(1L);
        }
        List<CentroCostoIva> otras = em.createQuery(
                "select e from CentroCostoIva e where e.idCentroCosto = :c and e.codigoIva = :s", CentroCostoIva.class)
                .setParameter("c", fila.getIdCentroCosto()).setParameter("s", fila.getCodigoIva()).getResultList();
        for (CentroCostoIva o : otras) {
            if (fila.getCodigo() == null || !fila.getCodigo().equals(o.getCodigo())) {
                throw new IncomeException("El centro ya tiene cuenta de IVA para la tarifa " + fila.getCodigoIva() + ".");
            }
        }
        if (fila.getCodigo() == null) {
            em.persist(fila);
            return fila;
        }
        return em.merge(fila);
    }

    @Override
    public void eliminarIva(Long id) throws Throwable {
        CentroCostoIva f = id != null ? em.find(CentroCostoIva.class, id) : null;
        if (f != null) {
            em.remove(f);
        }
    }
}
