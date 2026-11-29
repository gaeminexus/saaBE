package com.saa.ejb.crd.serviceImpl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.saa.ejb.cnt.service.EstadoCierreService;
import com.saa.ejb.crd.dao.DetalleCobroCreditoDaoService;
import com.saa.ejb.crd.dao.EventoPrestamoDaoService;
import com.saa.ejb.crd.service.ReglaCascadaCobros;
import com.saa.ejb.crd.service.VistaPreviaCascadaService;
import com.saa.ejb.crd.service.dto.VistaPreviaCascada;
import com.saa.ejb.crd.service.dto.VistaPreviaCascada.EventoVistaPrevia;
import com.saa.model.crd.DetalleCobroCredito;
import com.saa.model.crd.EventoPrestamo;
import com.saa.model.crd.Prestamo;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * D11 y D16, FASE 1 (P3-e1): vistas previas de SOLO LECTURA (no escriben ni re-aplican nada). Ver {@link ReglaCascadaCobros}.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.SUPPORTS)
public class VistaPreviaCascadaServiceImpl implements VistaPreviaCascadaService {

    @EJB
    private EventoPrestamoDaoService eventoPrestamoDaoService;
    @EJB
    private DetalleCobroCreditoDaoService detalleCobroCreditoDaoService;
    @EJB
    private EstadoCierreService estadoCierreService;
    @EJB
    private com.saa.ejb.crd.dao.PagoPrestamoDaoService pagoPrestamoDaoService;

    @Override
    public VistaPreviaCascada reversoEnCascada(Long idEvento, Long idEmpresa) throws Throwable {
        System.out.println("VistaPreviaCascadaService.reversoEnCascada - Evento: " + idEvento);
        if (idEvento == null || idEmpresa == null) {
            throw new IllegalArgumentException("idEvento e idEmpresa son obligatorios");
        }
        EventoPrestamo evento = eventoPrestamoDaoService.find(new EventoPrestamo(), idEvento);
        if (evento == null || evento.getPrestamo() == null) {
            throw new IllegalArgumentException("No existe el evento " + idEvento + " o no tiene préstamo");
        }
        VistaPreviaCascada vp = new VistaPreviaCascada();
        vp.setIdEvento(idEvento);
        vp.setIdPrestamo(evento.getPrestamo().getCodigo());
        List<EventoPrestamo> lista = new ArrayList<EventoPrestamo>();
        lista.add(evento);
        List<EventoPrestamo> posteriores = eventoPrestamoDaoService
            .selectVigentesPosterioresByPrestamo(evento.getPrestamo().getCodigo(), idEvento);
        if (posteriores != null) {
            lista.addAll(posteriores);
        }
        armar(vp, lista, idEvento, idEmpresa);
        if (com.saa.ejb.crd.service.ReglaAnularSoloUltimo.activa() && evento.getFecha() != null) {
            long codigoRef = 0L;
            List<com.saa.model.crd.PagoPrestamo> propios = pagoPrestamoDaoService.selectByEvento(idEvento);
            if (propios != null) {
                for (com.saa.model.crd.PagoPrestamo p : propios) {
                    if (p.getCodigo() != null && p.getCodigo() > codigoRef) {
                        codigoRef = p.getCodigo();
                    }
                }
            }
            agregaPagosPosteriores(vp, evento.getPrestamo().getCodigo(), evento.getFecha(), codigoRef, idEvento);
        }
        return vp;
    }

    @Override
    public VistaPreviaCascada abonoConPosteriores(Long idPrestamo, LocalDate fechaAbono, Long idEmpresa) throws Throwable {
        System.out.println("VistaPreviaCascadaService.abonoConPosteriores - Préstamo: " + idPrestamo + " - fecha: " + fechaAbono);
        if (idPrestamo == null || fechaAbono == null || idEmpresa == null) {
            throw new IllegalArgumentException("idPrestamo, fecha e idEmpresa son obligatorios");
        }
        VistaPreviaCascada vp = new VistaPreviaCascada();
        vp.setIdPrestamo(idPrestamo);
        vp.setFechaAbono(fechaAbono.toString());
        List<EventoPrestamo> lista = new ArrayList<EventoPrestamo>();
        List<EventoPrestamo> todos = eventoPrestamoDaoService.selectByPrestamo(idPrestamo);
        if (todos != null) {
            for (EventoPrestamo e : todos) {
                boolean vigente = e.getEstado() != null && e.getEstado() == 1L;
                if (vigente && e.getFecha() != null && e.getFecha().toLocalDate().isAfter(fechaAbono)) {
                    lista.add(e);
                }
            }
        }
        lista.sort((a, b) -> a.getFecha().compareTo(b.getFecha()));
        armar(vp, lista, null, idEmpresa);
        if (com.saa.ejb.crd.service.ReglaAnularSoloUltimo.activa()) {
            agregaPagosPosteriores(vp, idPrestamo, fechaAbono.atStartOfDay(), Long.MAX_VALUE, null);
        }
        return vp;
    }

    /** saa.cobros.anularSoloUltimo: lista los PGPR vigentes posteriores (evento o carga Petro) y los marca como impedimento. */
    private void agregaPagosPosteriores(VistaPreviaCascada vp, Long idPrestamo, LocalDateTime fechaRef, long codigoRef, Long idEventoPropio) throws Throwable {
        List<com.saa.model.crd.PagoPrestamo> vigentes = pagoPrestamoDaoService.selectVigentesByPrestamo(idPrestamo);
        java.util.Map<Long, com.saa.model.crd.PagoPrestamo> porCodigo = new java.util.HashMap<Long, com.saa.model.crd.PagoPrestamo>();
        if (vigentes != null) {
            for (com.saa.model.crd.PagoPrestamo p : vigentes) {
                porCodigo.put(p.getCodigo(), p);
            }
        }
        List<com.saa.ejb.crd.service.ReglaAnularSoloUltimo.PagoRef> refs = com.saa.ejb.crd.service.ReglaAnularSoloUltimo.posteriores(
            PagoRefs.de(vigentes), fechaRef, codigoRef, idEventoPropio);
        for (com.saa.ejb.crd.service.ReglaAnularSoloUltimo.PagoRef r : refs) {
            VistaPreviaCascada.PagoPosterior pp = new VistaPreviaCascada.PagoPosterior();
            pp.setIdPago(r.codigo);
            pp.setFecha(r.fecha.toString());
            pp.setValor(porCodigo.get(r.codigo).getValor());
            pp.setIdCarga(r.idCarga);
            pp.setIdEvento(r.idEvento);
            pp.setOrigen(com.saa.ejb.crd.service.ReglaAnularSoloUltimo.origen(r));
            vp.getPagosPosteriores().add(pp);
        }
        if (!refs.isEmpty()) {
            vp.setReaplicable(false);
            if (vp.getImpedimento() == null) {
                vp.setImpedimento(idEventoPropio != null ? com.saa.ejb.crd.service.ReglaAnularSoloUltimo.mensajeAnular(refs.get(0))
                    : com.saa.ejb.crd.service.ReglaAnularSoloUltimo.mensajeAbono(refs.get(0)));
            }
        }
    }

    private void armar(VistaPreviaCascada vp, List<EventoPrestamo> eventos, Long idOriginal, Long idEmpresa) throws Throwable {
        boolean todos = true;
        for (EventoPrestamo e : eventos) {
            EventoVistaPrevia ev = new EventoVistaPrevia();
            ev.setIdEvento(e.getCodigo());
            ev.setTipoOperacion(e.getTipoOperacion());
            LocalDateTime f = e.getFecha();
            ev.setFecha(f != null ? f.toString() : null);
            ev.setValor(e.getValor());
            ev.setUsuario(e.getUsuario());
            ev.setEsElOriginal(idOriginal != null && idOriginal.equals(e.getCodigo()));
            List<DetalleCobroCredito> cobros = detalleCobroCreditoDaoService.selectByEvento(e.getCodigo());
            ev.setConCbcr(cobros != null && !cobros.isEmpty());
            LocalDate dia = f != null ? f.toLocalDate() : null;
            ev.setMes(dia != null ? dia.getYear() + "-" + String.format("%02d", dia.getMonthValue()) : "sin fecha");
            ev.setCarteraAbierta(dia == null || !estadoCierreService.carteraCerrada(idEmpresa, dia));
            ev.setContableAbierta(dia == null || !estadoCierreService.contableCerrado(idEmpresa, dia));
            String motivo = ReglaCascadaCobros.motivoQueImpide(e.getCodigo(), e.getTipoOperacion(), ev.isConCbcr(),
                ev.isCarteraAbierta(), ev.isContableAbierta(), ev.getMes());
            ev.setMotivo(motivo);
            ev.setReaplicable(motivo == null);
            if (motivo != null) {
                todos = false;
                if (vp.getImpedimento() == null) {
                    vp.setImpedimento(motivo);
                }
            }
            vp.getEventos().add(ev);
        }
        vp.setReaplicable(todos);
    }
}
