package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.saa.basico.util.IncomeException;
import com.saa.ejb.crd.dao.EntidadDaoService;
import com.saa.ejb.crd.dao.ParticipeDaoService;
import com.saa.ejb.crd.service.DescuentoPostDecesoService;
import com.saa.ejb.crd.service.ReglaFallecimiento;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.DescuentoPostDeceso;
import com.saa.ejb.crd.service.dto.FallecimientoDtos.DescuentosPostDeceso;
import com.saa.model.crd.Aporte;
import com.saa.model.crd.Entidad;
import com.saa.model.crd.PagoPrestamo;
import com.saa.model.crd.Participe;
import com.saa.rubros.EstadoParticipeEntidad;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@Stateless
public class DescuentoPostDecesoServiceImpl implements DescuentoPostDecesoService {

    @PersistenceContext
    private EntityManager em;

    @EJB
    private EntidadDaoService entidadDaoService;

    @EJB
    private ParticipeDaoService participeDaoService;

    @SuppressWarnings("unchecked")
    @Override
    public DescuentosPostDeceso detectar(Long idEntidad) throws Throwable {
        System.out.println("DescuentoPostDecesoService.detectar - entidad: " + idEntidad);
        String apagada = ReglaFallecimiento.errorSiApagada();
        if (apagada != null) {
            throw new IncomeException(apagada);
        }
        if (idEntidad == null) {
            throw new IncomeException("PARAMETRO_INVALIDO: el partícipe es obligatorio");
        }
        Entidad entidad = entidadDaoService.find(new Entidad(), idEntidad);
        if (entidad == null) {
            throw new IncomeException("PARTICIPE_NO_ENCONTRADO: no existe el partícipe " + idEntidad);
        }
        if (entidad.getIdEstado() == null || entidad.getIdEstado() != EstadoParticipeEntidad.CESANTE_FALLECIDO) {
            throw new IncomeException("ESTADO_NO_PERMITE: el partícipe " + idEntidad + " no está registrado como fallecido.");
        }
        LocalDate fechaDeceso = fechaDeceso(idEntidad);
        if (fechaDeceso == null) {
            throw new IncomeException("FECHA_INVALIDA: el partícipe no tiene fecha de deceso en su ficha.");
        }
        LocalDateTime desde = fechaDeceso.plusDays(1).atStartOfDay();

        DescuentosPostDeceso r = new DescuentosPostDeceso();
        r.idEntidad = idEntidad;
        r.fechaDeceso = fechaDeceso;

        // Pagos de préstamo de una carga Petro (vigentes) con fecha posterior al día del deceso.
        List<PagoPrestamo> pagos = em.createQuery("select p from PagoPrestamo p where p.prestamo.entidad.codigo = :e and p.cargaArchivo is not null "
            + "and (p.anulado is null or p.anulado = 0) and p.fecha >= :desde order by p.fecha, p.codigo")
            .setParameter("e", idEntidad).setParameter("desde", desde).getResultList();
        for (PagoPrestamo p : pagos) {
            if (!ReglaFallecimiento.esPosteriorAlDeceso(p.getFecha(), fechaDeceso)) {
                continue;
            }
            DescuentoPostDeceso d = new DescuentoPostDeceso();
            d.clase = "PAGO";
            d.id = p.getCodigo();
            d.idPrestamo = p.getPrestamo() != null ? p.getPrestamo().getCodigo() : null;
            d.idAsoprep = p.getPrestamo() != null ? p.getPrestamo().getIdAsoprep() : null;
            d.idCarga = p.getCargaArchivo() != null ? p.getCargaArchivo().getCodigo() : null;
            d.fecha = p.getFecha();
            d.valor = redondear(p.getValor());
            d.diasDespuesDelDeceso = ChronoUnit.DAYS.between(fechaDeceso, p.getFecha().toLocalDate());
            r.totalPagos += d.valor;
            r.descuentos.add(d);
        }

        // Aportes positivos de una carga Petro con fecha posterior al día del deceso.
        List<Aporte> aportes = em.createQuery("select a from Aporte a where a.entidad.codigo = :e and a.cargaArchivo is not null "
            + "and a.valor > 0 and a.fechaTransaccion >= :desde order by a.fechaTransaccion, a.codigo")
            .setParameter("e", idEntidad).setParameter("desde", desde).getResultList();
        for (Aporte a : aportes) {
            if (!ReglaFallecimiento.esPosteriorAlDeceso(a.getFechaTransaccion(), fechaDeceso)) {
                continue;
            }
            DescuentoPostDeceso d = new DescuentoPostDeceso();
            d.clase = "APORTE";
            d.id = a.getCodigo();
            d.idTipoAporte = a.getTipoAporte() != null ? a.getTipoAporte().getCodigo() : null;
            d.tipoAporte = a.getTipoAporte() != null ? a.getTipoAporte().getNombre() : null;
            d.idCarga = a.getCargaArchivo() != null ? a.getCargaArchivo().getCodigo() : null;
            d.reclasificable = d.idTipoAporte != null && com.saa.rubros.CrdLineaAsiento.aux1ParaTipoAporte(d.idTipoAporte) != null && !ReglaFallecimiento.esRendimiento(d.idTipoAporte);
            d.fecha = a.getFechaTransaccion();
            d.valor = redondear(a.getValor());
            d.diasDespuesDelDeceso = ChronoUnit.DAYS.between(fechaDeceso, a.getFechaTransaccion().toLocalDate());
            r.totalAportes += d.valor;
            r.descuentos.add(d);
        }
        r.totalPagos = redondear(r.totalPagos);
        r.totalAportes = redondear(r.totalAportes);
        r.total = redondear(r.totalPagos + r.totalAportes);
        if (!r.descuentos.isEmpty()) {
            r.advertencias.add("Petro descontó " + r.total + " después del deceso (" + r.descuentos.size() + " movimiento(s)). Lo descontado después de que el"
                + " seguro extinguió la deuda corresponde a los herederos; la regla de lo descontado antes de aplicar el desgravamen la decide el líder.");
        }
        return r;
    }

    private LocalDate fechaDeceso(Long idEntidad) throws Throwable {
        Participe ultimo = null;
        List<Participe> fichas = participeDaoService.selectByEntidad(idEntidad);
        if (fichas != null) {
            for (Participe f : fichas) {
                if (ultimo == null || (f.getCodigo() != null && ultimo.getCodigo() != null && f.getCodigo() > ultimo.getCodigo())) {
                    ultimo = f;
                }
            }
        }
        return ultimo != null && ultimo.getFechaFallecimiento() != null ? ultimo.getFechaFallecimiento().toLocalDate() : null;
    }

    private static double redondear(Double v) {
        return v == null ? 0.0 : Math.round(v * 100.0) / 100.0;
    }
}
